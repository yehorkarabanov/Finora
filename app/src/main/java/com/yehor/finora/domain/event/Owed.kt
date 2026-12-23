package com.yehor.finora.domain.event

import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money

/** [from] owes [to] this [amount]; null is me. */
data class Owed(val from: EventPerson?, val to: EventPerson?, val amount: Money) {
    /** False for a debt between other people, which is never written to accounts. */
    val isMine: Boolean get() = from == null || to == null
}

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
