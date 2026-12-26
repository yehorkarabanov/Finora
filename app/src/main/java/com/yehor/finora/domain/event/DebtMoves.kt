package com.yehor.finora.domain.event

import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money

/** [amount] of what [from] owes me becomes what [to] owes me: a transfer from one debt to the other. */
data class DebtMove(val from: EventPerson, val to: EventPerson, val amount: Money)

/** Stands for me among the people, whose ids start at 1. */
private const val ME = 0L

/** The balance of an account now, null when it isn't known. */
typealias DebtOf = (accountId: Long) -> Money?

/**
 * The moves between debts that leave the fewest payments. Nobody pays or gets more or less in total, and neither do I.
 * Whoever has a debt in another currency, or one the app can't write to, keeps their lines. What came back outside the
 * event is no longer owed, so it is not moved either: [debtOf] says what the debts are without the moves of before.
 */
fun Event.debtMoves(debtOf: DebtOf = { null }): List<DebtMove> {
    val lines = owedReasons().map { it.owed }.netted().map { it.copy(amount = it.open(it.person?.account?.id?.let(debtOf))) }.filter { it.amount.amountMinor > 0 }
    // Whoever is only a name gets one debt, so all of theirs is moved in one currency.
    val named = HashMap<Long, Currency>()
    return lines.map { it.amount.currency }.distinct().flatMap { currency ->
        lines.filter { it.amount.currency == currency }.moves(currency) { person -> person.account?.currency ?: named[person.id] ?: currency }.onEach { (from, to) ->
            listOf(from, to).filter { it.account == null }.forEach { named[it.id] = currency }
        }
    }
}

/** The event as it would be with as few payments as possible, and the debts with it. */
fun Event.withFewestTransfers(debtOf: DebtOf = { null }): Pair<Event, DebtOf> {
    val before = withoutMoves()
    val without = debtOf.with(transfers - before.transfers.toSet(), undone = true)
    val at = purchases.maxOfOrNull { it.occurredAt } ?: createdAt
    val moves = before.debtMoves(without).map { EventTransfer(0, it.from, it.to, it.amount, it.amount, at, isMove = true) }
    return before.copy(transfers = before.transfers + moves, fewestTransfers = true) to without.with(moves)
}

/** These debts after [transfers] between them, or before when they are [undone]. */
private fun DebtOf.with(transfers: List<EventTransfer>, undone: Boolean = false): DebtOf = { id ->
    invoke(id)?.let { now ->
        transfers.fold(now) { sum, transfer ->
            val taken = if (transfer.from?.account?.id == id) transfer.sent else Money.zero(now.currency)
            val put = if (transfer.to?.account?.id == id) transfer.received else Money.zero(now.currency)
            if (undone) sum + taken - put else sum - taken + put
        }
    }
}

/**
 * How many payments are left now and how many there would be with the debts folded; null when that saves nothing. A line
 * that is paid already is not a payment.
 */
fun Event.fewerTransfers(debtOf: DebtOf): Pair<Int, Int>? {
    fun Event.payments(debtOf: DebtOf) = owed().count { it.open(it.person?.account?.id?.let(debtOf)).amountMinor > 0 }
    val (folded, debts) = withFewestTransfers(debtOf)
    return (payments(debtOf) to folded.payments(debts)).takeIf { (now, then) -> then < now }
}

/** The event as it is without folding anything. */
fun Event.withoutMoves(): Event = copy(transfers = transfers.filterNot { it.canUndo }, fewestTransfers = false)

private fun List<Owed>.moves(currency: Currency, debtIn: (EventPerson) -> Currency): List<DebtMove> {
    // Somebody outside of the event has no place in it to move a debt to: their ids are negative.
    val movable = flatMap { listOfNotNull(it.from, it.to) }.distinctBy { it.id }
        .filter { it.id > ME && it.canOwe && debtIn(it) == currency }.associateBy { it.id }
    val folded = filter { line -> listOfNotNull(line.from, line.to).all { it.id in movable } }
    val settled = FewestTransfers.settle(folded.balances())
    if (settled.size >= folded.size) return emptyList()

    // How much more each person will owe me than now.
    val change = LinkedHashMap<Long, Long>()
    folded.filter { it.isMine }.forEach { line -> change.merge(line.person!!.id, if (line.to == null) -line.amount.amountMinor else line.amount.amountMinor, Long::plus) }
    settled.forEach { (from, to, amount) ->
        if (to == ME) change.merge(from, amount, Long::plus)
        if (from == ME) change.merge(to, -amount, Long::plus)
    }
    // My own total stays, so what some owe more is what others owe less.
    val less = LinkedHashMap(change.filterValues { it < 0 }.mapValues { -it.value })
    return change.filterValues { it > 0 }.flatMap { (to, more) ->
        var left = more
        buildList {
            while (left > 0) {
                val (from, available) = less.entries.first()
                val amount = minOf(left, available)
                add(DebtMove(movable.getValue(from), movable.getValue(to), Money(amount, currency)))
                if (amount == available) less.remove(from) else less[from] = available - amount
                left -= amount
            }
        }
    }
}

/** The lines between others, folded: those are in nobody's accounts here, so they only have to add up. */
internal fun List<Owed>.withFewestBetweenOthers(): List<Owed> {
    val (mine, others) = partition { it.isMine }
    return mine + others.groupBy { it.amount.currency }.flatMap { (currency, lines) ->
        val people = lines.flatMap { listOfNotNull(it.from, it.to) }.associateBy { it.id }
        val settled = FewestTransfers.settle(lines.balances())
        if (settled.size >= lines.size) lines else settled.map { (from, to, amount) -> Owed(people.getValue(from), people.getValue(to), Money(amount, currency)) }
    }
}

/** What each person is to get, all in one currency. */
private fun List<Owed>.balances(): Map<Long, Long> {
    val sums = LinkedHashMap<Long, Long>()
    forEach { line ->
        sums.merge(line.to?.id ?: ME, line.amount.amountMinor, Long::plus)
        sums.merge(line.from?.id ?: ME, -line.amount.amountMinor, Long::plus)
    }
    return sums
}
