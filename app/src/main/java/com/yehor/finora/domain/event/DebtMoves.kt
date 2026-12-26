package com.yehor.finora.domain.event

import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money

/** [amount] of what [from] owes me becomes what [to] owes me: a transfer from one debt to the other. */
data class DebtMove(val from: EventPerson, val to: EventPerson, val amount: Money)

/** Stands for me among the people, whose ids start at 1. */
private const val ME = 0L

/**
 * The moves between debts that leave the fewest payments. Nobody pays or gets more or less in total, and neither do I.
 * Whoever has a debt in another currency, or one the app can't write to, keeps their lines.
 */
fun Event.debtMoves(): List<DebtMove> {
    val lines = withoutMoves().owedReasons().map { it.owed }.netted()
    return lines.map { it.amount.currency }.distinct().flatMap { currency -> lines.filter { it.amount.currency == currency }.moves(currency) }
}

/** The event as it would be with as few payments as possible. */
fun Event.withFewestTransfers(): Event {
    val at = purchases.maxOfOrNull { it.occurredAt } ?: createdAt
    val moves = debtMoves().map { EventTransfer(0, it.from, it.to, it.amount, it.amount, at, isMove = true) }
    return withoutMoves().let { it.copy(transfers = it.transfers + moves, fewestTransfers = true) }
}

/** How many payments are left now and how many there would be with the debts folded; null when that saves nothing. */
fun Event.fewerTransfers(): Pair<Int, Int>? = (owed().size to withFewestTransfers().owed().size).takeIf { (now, folded) -> folded < now }

/** The event as it is without folding anything. */
fun Event.withoutMoves(): Event = copy(transfers = transfers.filterNot { it.isMove }, fewestTransfers = false)

private fun List<Owed>.moves(currency: Currency): List<DebtMove> {
    val movable = flatMap { listOfNotNull(it.from, it.to) }.distinctBy { it.id }
        .filter { it.canOwe && (it.account == null || it.account.currency == currency) }.associateBy { it.id }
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
