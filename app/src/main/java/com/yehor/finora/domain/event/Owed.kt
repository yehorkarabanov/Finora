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

/** Tells a line from the others of its list, whatever its amount is at the moment. */
val Owed.key: String get() = "$fromId $toId ${amount.currency.code}"

/** One thing that makes up what two people owe each other; [origin] says how a share of a purchase was worked out. */
data class OwedReason(val owed: Owed, val source: Source, val origin: ShareOrigin? = null) {
    sealed interface Source {
        data class Purchase(val purchase: EventPurchase) : Source
        data class Transfer(val transfer: EventTransfer) : Source
    }
}

/** A reason as one line of "who owes whom" has it: an [amount] that made the line smaller is negative. */
data class OwedPart(val amount: Money, val source: OwedReason.Source, val origin: ShareOrigin?)

/** Everything that says who owes whom, the split purchases first, each kind from the oldest on. */
fun Event.owedReasons(): List<OwedReason> =
    purchases.asReversed().filter { it.isSplit }.flatMap { owedFor(it) } +
        transfers.flatMap { transfer -> transfer.owed().map { OwedReason(it, OwedReason.Source.Transfer(transfer)) } }

/** What [line] is made of. */
fun List<OwedReason>.partsOf(line: Owed): List<OwedPart> = mapNotNull { (owed, source, origin) ->
    when {
        owed.amount.currency != line.amount.currency -> null
        owed.from?.id == line.from?.id && owed.to?.id == line.to?.id -> OwedPart(owed.amount, source, origin)
        owed.from?.id == line.to?.id && owed.to?.id == line.from?.id -> OwedPart(-owed.amount, source, origin)
        else -> null
    }
}

/**
 * What a line that consists of these was before it was put on a debt in another currency; null when no part of it was, or
 * not every one from the same currency.
 */
fun List<OwedPart>.beforeConversion(): Money? {
    val shares = map { part -> part.origin?.share?.takeIf { it.currency != part.amount.currency }?.let { if (part.amount.amountMinor < 0) -it else it } ?: return null }
    return shares.takeIf { all -> all.isNotEmpty() && all.all { it.currency == all.first().currency } }?.reduce(Money::plus)
}

private fun Event.owedFor(purchase: EventPurchase): List<OwedReason> {
    val source = OwedReason.Source.Purchase(purchase)
    return when (purchase) {
        is MyPurchase -> purchase.expense.split?.let { split ->
            val origins = split.origins()
            split.shares.map { share ->
                val person = people.find { it.account?.id == share.account.id } ?: EventPerson.outside(share.account)
                OwedReason(Owed(person, null, share.recorded), source, origins.of(share.share, share.rule, share.recorded, share.rate))
            }
        }.orEmpty()
        is TheirPurchase -> {
            val split = purchase.split
            val origins = split?.origins(purchase.total)
            // My share is owed only as far as their debt paid it.
            val spent = purchase.expense?.entries?.find { it.money.amountMinor < 0 && it.account.id == purchase.payer.account?.id }?.let { -it.money }
            // An expense that was changed on its own since is no longer that share.
            val mine = split?.mine?.takeIf { spent != null && (spent.currency != it.currency || spent == it) }
            val myOrigin = if (mine != null && split.myRule != null && spent != null) origins?.of(mine, split.myRule, spent, split.myRate) else null
            listOfNotNull(spent?.let { OwedReason(Owed(null, purchase.payer, it), source, myOrigin) }) +
                split?.shares.orEmpty()
                    .filter { it.person.id != purchase.payer.id }
                    .map { OwedReason(Owed(it.person, purchase.payer, it.share), source, origins?.of(it.share, it.rule)) }
        }
    }
}

/**
 * Money going one way is a debt going the other way. When a debt moves from Vadym to Anna, Vadym owes me less, Anna owes me
 * more, and what she owes him is less by the same.
 */
internal fun EventTransfer.owed(): List<Owed> = listOfNotNull(
    from?.let { Owed(null, it, sent) },
    to?.let { Owed(it, null, received) },
    if (from != null && to != null) Owed(from, to, sent) else null,
)

/**
 * Who owes whom after everything that is split, moved and paid back so far. Repayments that don't belong to the event are
 * not a part of it, see [Owed.open].
 */
fun Event.owed(): List<Owed> {
    val lines = owedReasons().map { it.owed }.netted().ledBetweenOthers(routes, people.associateBy { it.id })
    if (!fewestTransfers) return lines
    // Whoever settles through somebody has the one line that was asked for.
    val (direct, led) = lines.partition { routes.isDirect(it.fromId) && routes.isDirect(it.toId) }
    return (direct.withFewestBetweenOthers() + led).sortedBy { if (it.isMine) 0 else 1 }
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
        val from = owed.fromId
        val to = owed.toId
        if (from == to) return@forEach
        val key = Couple(minOf(from, to), maxOf(from, to), owed.amount.currency)
        first.getOrPut(key) { owed }
        val signed = if (from == key.a) owed.amount else -owed.amount
        sums[key] = sums[key]?.plus(signed) ?: signed
    }
    return first.mapNotNull { (key, owed) ->
        val sum = sums.getValue(key)
        // The two people as the positive sum reads: a owes b.
        val (a, b) = if (owed.fromId == key.a) owed.from to owed.to else owed.to to owed.from
        when {
            sum.amountMinor > 0 -> Owed(a, b, sum)
            sum.amountMinor < 0 -> Owed(b, a, -sum)
            else -> null
        }
    }.sortedBy { if (it.isMine) 0 else 1 }
}
