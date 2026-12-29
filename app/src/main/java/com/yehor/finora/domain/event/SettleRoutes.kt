package com.yehor.finora.domain.event

import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money

/**
 * Who of an event settles up through whom, by the ids of its people; [ME] is me. Whoever settles through somebody has one
 * line, with them: everything they owe and are owed goes that way. Whoever is no key here settles with everybody
 * directly. There is never a circle.
 */
data class SettleRoutes(val through: Map<Long, Long> = emptyMap()) {
    init {
        through.keys.forEach { wayUp(it) }
    }

    val isEmpty: Boolean get() = through.isEmpty()

    fun isDirect(who: Long): Boolean = who !in through

    /** The same with [who] settling through [through], or directly when that is null. */
    fun with(who: Long, through: Long?): SettleRoutes =
        SettleRoutes(if (through == null) this.through - who else this.through + (who to through))

    /** Those of [everybody] whom [who] can settle through: not themselves, and nobody who settles through them. */
    fun choices(who: Long, everybody: List<Long>): List<Long> = everybody.filter { who !in wayUp(it) }

    /** The way a debt of [from] to [to] takes, both included. */
    fun path(from: Long, to: Long): List<Long> {
        val up = wayUp(from)
        val down = wayUp(to)
        val common = up.firstOrNull { it in down } ?: return up + down.reversed()
        return up.take(up.indexOf(common) + 1) + down.take(down.indexOf(common)).reversed()
    }

    /** [who], whom they settle through, whom those settle through, and so on. */
    private fun wayUp(who: Long): List<Long> = buildList {
        var next: Long? = who
        while (next != null) {
            require(next !in this) { "$next settles through themselves" }
            add(next)
            next = through[next]
        }
    }

    companion object {
        /** Stands for me among the people, whose ids start at 1. */
        const val ME = 0L
    }
}

internal val Owed.fromId: Long get() = from?.id ?: SettleRoutes.ME
internal val Owed.toId: Long get() = to?.id ?: SettleRoutes.ME

/**
 * What changes on my accounts when these lines go their ways: a line that passes me, or ends at me beside somebody else
 * than now, moves its amount between the two debts. Together with the line it cancels out, so the rest of the way is what
 * is left between the others (see [ledBetweenOthers]). A pair one of whom [canMove] refuses keeps its lines.
 */
internal fun List<Owed>.movesAlong(routes: SettleRoutes, people: Map<Long, EventPerson>, canMove: (EventPerson, Currency) -> Boolean): List<DebtMove> {
    val sums = LinkedHashMap<Triple<Long, Long, Currency>, Long>()
    forEach { line ->
        val path = routes.path(line.fromId, line.toId)
        val me = path.indexOf(SettleRoutes.ME)
        if (me < 0) return@forEach
        // Who I would be owed by, and who I would owe; at an end of the way it is whoever the line is with now.
        val owesMe = path.getOrElse(me - 1) { line.toId }
        val owedByMe = path.getOrElse(me + 1) { line.fromId }
        if (owesMe == owedByMe) return@forEach
        val isOrdered = owedByMe < owesMe
        val pair = Triple(minOf(owedByMe, owesMe), maxOf(owedByMe, owesMe), line.amount.currency)
        sums.merge(pair, if (isOrdered) line.amount.amountMinor else -line.amount.amountMinor, Long::plus)
    }
    return sums.filterValues { it != 0L }.mapNotNull { (pair, minor) ->
        val (low, high, currency) = pair
        val a = people[low] ?: return@mapNotNull null
        val b = people[high] ?: return@mapNotNull null
        if (!canMove(a, currency) || !canMove(b, currency)) return@mapNotNull null
        if (minor > 0) DebtMove(a, b, Money(minor, currency)) else DebtMove(b, a, Money(-minor, currency))
    }
}

/** The lines between others the way they go; mine are what my accounts say. Where a way passes me, I am left out of it. */
internal fun List<Owed>.ledBetweenOthers(routes: SettleRoutes, people: Map<Long, EventPerson>): List<Owed> {
    if (routes.isEmpty) return this
    return flatMap { line ->
        if (line.isMine) return@flatMap listOf(line)
        // Somebody outside of the event has no way in it.
        val path = routes.path(line.fromId, line.toId).filter { it != SettleRoutes.ME }
        path.zipWithNext { a, b -> Owed(people[a] ?: line.from, people[b] ?: line.to, line.amount) }
    }.netted()
}
