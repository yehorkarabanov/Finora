package com.yehor.finora.domain.event

import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money

/** [from] owes [to] this [amount]; null is me. */
data class Owed(val from: EventPerson?, val to: EventPerson?, val amount: Money) {
    /** False for a debt between other people, which is never written to accounts. */
    val isMine: Boolean get() = from == null || to == null

    /** The other one of a line of mine. */
    val person: EventPerson? get() = from ?: to

    /**
     * What is still open of a line of mine while the person's whole [debt] is that much: nobody can owe me more for an
     * event than they owe me at all, so money that came back without a word about the event counts as well.
     */
    fun open(debt: Money?): Money {
        if (!isMine || debt == null || debt.currency != amount.currency) return amount
        val owed = if (to == null) debt.amountMinor else -debt.amountMinor
        return Money(amount.amountMinor.coerceAtMost(owed.coerceAtLeast(0)), amount.currency)
    }
}

/** One thing that makes up what two people owe each other. */
data class OwedReason(val owed: Owed, val source: Source) {
    sealed interface Source {
        data class Purchase(val purchase: EventPurchase) : Source
        data class Transfer(val transfer: EventTransfer) : Source
    }
}

/** Everything that says who owes whom, the split purchases first, each kind from the oldest on. */
fun Event.owedReasons(): List<OwedReason> =
    purchases.asReversed().filter { it.isSplit }.flatMap { purchase -> owedFor(purchase).map { OwedReason(it, OwedReason.Source.Purchase(purchase)) } } +
        transfers.flatMap { transfer -> transfer.owed().map { OwedReason(it, OwedReason.Source.Transfer(transfer)) } }

/** What [line] is made of: a reason that made it smaller is negative. */
fun Event.reasonsFor(line: Owed): List<Pair<Money, OwedReason.Source>> = owedReasons().mapNotNull { (owed, source) ->
    when {
        owed.amount.currency != line.amount.currency -> null
        owed.from?.id == line.from?.id && owed.to?.id == line.to?.id -> owed.amount to source
        owed.from?.id == line.to?.id && owed.to?.id == line.from?.id -> -owed.amount to source
        else -> null
    }
}

private fun Event.owedFor(purchase: EventPurchase): List<Owed> = when (purchase) {
    is MyPurchase -> purchase.expense.split?.shares.orEmpty().map { share ->
        Owed(people.find { it.account?.id == share.account.id } ?: EventPerson.outside(share.account), null, share.recorded)
    }
    is TheirPurchase -> {
        // My share is owed only as far as their debt paid it.
        val mine = purchase.expense?.entries?.find { it.money.amountMinor < 0 && it.account.id == purchase.payer.account?.id }
        listOfNotNull(mine?.let { Owed(null, purchase.payer, -it.money) }) +
            purchase.split?.shares.orEmpty()
                .filter { it.person.id != purchase.payer.id }
                .map { Owed(it.person, purchase.payer, it.share) }
    }
}

/**
 * Money going one way is a debt going the other way. When a debt moves from Vadym to Anna, Vadym owes me less, Anna owes me
 * more, and what she owes him is less by the same.
 */
private fun EventTransfer.owed(): List<Owed> = listOfNotNull(
    from?.let { Owed(null, it, sent) },
    to?.let { Owed(it, null, received) },
    if (from != null && to != null) Owed(from, to, sent) else null,
)

/**
 * Who owes whom after everything that is split, moved and paid back so far. Repayments that don't belong to the event are
 * not a part of it, see [Owed.open].
 */
fun Event.owed(): List<Owed> {
    val lines = owedReasons().map { it.owed }.netted()
    return if (fewestTransfers) lines.withFewestBetweenOthers() else lines
}

/**
 * Nothing is left to do: every purchase is split and every line of mine is paid. [debtOf] is the balance of an account now.
 */
fun Event.isSettled(debtOf: (accountId: Long) -> Money?): Boolean = !isOpen && openLines(debtOf).isEmpty()

/** My lines with what is still open of each, without those that are paid. */
fun Event.openLines(debtOf: (accountId: Long) -> Money?): List<Owed> = owed().filter { it.isMine }
    .map { it.copy(amount = it.open(it.person?.account?.id?.let(debtOf))) }
    .filter { it.amount.amountMinor > 0 }

/**
 * One line per pair of people and currency, with what they owe each other set off; equal amounts leave no line. Mine
 * come first, in the order the people appear, then those between others.
 */
fun List<Owed>.netted(): List<Owed> {
    data class Couple(val a: Long, val b: Long, val currency: Currency)

    val first = LinkedHashMap<Couple, Owed>()
    val sums = HashMap<Couple, Money>()
    forEach { owed ->
        val from = owed.from?.id ?: 0
        val to = owed.to?.id ?: 0
        if (from == to) return@forEach
        val key = Couple(minOf(from, to), maxOf(from, to), owed.amount.currency)
        first.getOrPut(key) { owed }
        val signed = if (from == key.a) owed.amount else -owed.amount
        sums[key] = sums[key]?.plus(signed) ?: signed
    }
    return first.mapNotNull { (key, owed) ->
        val sum = sums.getValue(key)
        // The two people as the positive sum reads: a owes b.
        val (a, b) = if ((owed.from?.id ?: 0) == key.a) owed.from to owed.to else owed.to to owed.from
        when {
            sum.amountMinor > 0 -> Owed(a, b, sum)
            sum.amountMinor < 0 -> Owed(b, a, -sum)
            else -> null
        }
    }.sortedBy { if (it.isMine) 0 else 1 }
}
