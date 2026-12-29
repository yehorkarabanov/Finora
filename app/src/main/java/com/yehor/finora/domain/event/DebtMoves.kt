package com.yehor.finora.domain.event

import com.yehor.finora.domain.event.SettleRoutes.Companion.ME
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money

/** [amount] of what [from] owes me becomes what [to] owes me: a transfer from one debt to the other. */
data class DebtMove(val from: EventPerson, val to: EventPerson, val amount: Money)

/** The balance of an account now, null when it isn't known. */
typealias DebtOf = (accountId: Long) -> Money?

/**
 * The moves between debts that this event without any moves asks for: first whoever settles through somebody, then what
 * leaves the fewest payments between the others, when that is on. Nobody pays or gets more or less in total, and neither
 * do I. Whoever has a debt in another currency, or one the app can't write to, keeps their lines. What came back outside
 * the event is no longer owed, so it is not moved either: [debtOf] says what the debts are without the moves of before.
 */
fun Event.debtMoves(debtOf: DebtOf = { null }): List<DebtMove> {
    val lines = owedReasons().map { it.owed }.netted().map { it.copy(amount = it.open(it.person?.account?.id?.let(debtOf))) }.filter { it.amount.amountMinor > 0 }
    val byId = people.associateBy { it.id }
    // Whoever is only a name gets one debt, so all of theirs is moved in one currency.
    val named = HashMap<Long, Currency>()
    fun debtIn(person: EventPerson, or: Currency) = person.account?.currency ?: named[person.id] ?: or
    fun List<DebtMove>.named() = onEach { move ->
        listOf(move.from, move.to).filter { it.account == null }.forEach { named.putIfAbsent(it.id, move.amount.currency) }
    }
    return lines.map { it.amount.currency }.distinct().flatMap { currency ->
        val own = lines.filter { it.amount.currency == currency }
        val led = own.movesAlong(routes, byId) { person, inCurrency -> person.canOwe && debtIn(person, inCurrency) == inCurrency }.named()
        if (!fewestTransfers) return@flatMap led
        val left = (own + led.flatMap { it.asTransfer(0).owed() }).netted().ledBetweenOthers(routes, byId)
        val direct = left.filter { routes.isDirect(it.fromId) && routes.isDirect(it.toId) }
        led + direct.moves(currency) { debtIn(it, currency) }.named()
    }
}

private fun DebtMove.asTransfer(at: Long) = EventTransfer(0, from, to, amount, amount, at, isMove = true)

/** The event with its moves made anew by the rules it has now, and the debts with it. */
fun Event.resettled(debtOf: DebtOf = { null }): Pair<Event, DebtOf> {
    val before = undone()
    val without = debtOf.with(transfers - before.transfers.toSet(), undone = true)
    val at = purchases.maxOfOrNull { it.occurredAt } ?: createdAt
    val moves = before.debtMoves(without).map { it.asTransfer(at) }
    return before.copy(transfers = before.transfers + moves) to without.with(moves)
}

/** The event as it would be with as few payments as possible, and the debts with it. */
fun Event.withFewestTransfers(debtOf: DebtOf = { null }): Pair<Event, DebtOf> = copy(fewestTransfers = true).resettled(debtOf)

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

/** How many payments are left. A line that is paid already is not one. */
fun Event.payments(debtOf: DebtOf): Int = owed().count { it.open(it.person?.account?.id?.let(debtOf)).amountMinor > 0 }

/** How many payments are left now and how many there would be with the debts folded; null when that saves nothing. */
fun Event.fewerTransfers(debtOf: DebtOf): Pair<Int, Int>? {
    val (folded, debts) = withFewestTransfers(debtOf)
    return (payments(debtOf) to folded.payments(debts)).takeIf { (now, then) -> then < now }
}

/** Having the fewest payments moves something now, besides what goes through somebody anyway. */
fun Event.isFolded(debtOf: DebtOf): Boolean {
    fun Event.moved() = transfers.filter { it.isMove }.map { Triple(it.from?.id, it.to?.id, it.sent) }.toSet()
    return fewestTransfers && copy(fewestTransfers = false).resettled(debtOf).first.moved() != moved()
}

/** How many payments there are while everybody settles up through [routes]. */
fun Event.paymentsAlong(routes: SettleRoutes, debtOf: DebtOf): Int = copy(routes = routes).resettled(debtOf).let { (event, debts) -> event.payments(debts) }

/** The event without what the app has moved; its rules stay, so that it can be moved anew. */
fun Event.undone(): Event = copy(transfers = transfers.filterNot { it.canUndo })

/** The event as it is when everybody settles with everybody directly. */
fun Event.withoutMoves(): Event = undone().copy(fewestTransfers = false, routes = SettleRoutes())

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
        sums.merge(line.toId, line.amount.amountMinor, Long::plus)
        sums.merge(line.fromId, -line.amount.amountMinor, Long::plus)
    }
    return sums
}
