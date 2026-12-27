package com.yehor.finora.domain.event

/** [from] pays [to]: two of the people whose balances were settled. */
data class Settlement(val from: Long, val to: Long, val amount: Long)

/** Works out who pays whom so that everybody is even with as few payments as possible. */
object FewestTransfers {
    /** Up to this many people every way to group them is tried; more would take too long and settle almost as well. */
    private const val EXACT = 14

    /**
     * [balances] is what each person is to get, negative for what they are to pay; together they are 0. People whose
     * balances add up to 0 among themselves need one payment less, so the most such groups give the fewest payments.
     */
    fun settle(balances: Map<Long, Long>): List<Settlement> {
        val open = balances.filterValues { it != 0L }.toList()
        require(open.sumOf { it.second } == 0L) { "The balances don't add up to 0" }
        val groups = if (open.size <= EXACT) groups(open) else listOf(open)
        return groups.flatMap(::payOff)
    }

    /** As many groups as possible, each adding up to 0. */
    private fun groups(open: List<Pair<Long, Long>>): List<List<Pair<Long, Long>>> {
        val full = (1 shl open.size) - 1
        val sums = LongArray(full + 1)
        // The most groups within a set of people, and the person to leave out next to get there.
        val most = IntArray(full + 1)
        val leaves = IntArray(full + 1)
        for (set in 1..full) {
            val lowest = set.countTrailingZeroBits()
            sums[set] = sums[set and (set - 1)] + open[lowest].second
            var best = -1
            for (i in open.indices) {
                if (set and (1 shl i) == 0) continue
                val without = most[set xor (1 shl i)]
                if (without > best) {
                    best = without
                    leaves[set] = i
                }
            }
            most[set] = best + if (sums[set] == 0L) 1 else 0
        }
        val groups = mutableListOf<MutableList<Pair<Long, Long>>>()
        var set = full
        while (set != 0) {
            if (sums[set] == 0L) groups += mutableListOf<Pair<Long, Long>>()
            groups.last() += open[leaves[set]]
            set = set xor (1 shl leaves[set])
        }
        // In the order of the people, so that the same event always reads the same.
        val order = open.withIndex().associate { (i, person) -> person.first to i }
        return groups.map { group -> group.sortedBy { order.getValue(it.first) } }.sortedBy { order.getValue(it.first().first) }
    }

    /** Whoever owes the most pays whoever gets the most: every payment makes somebody even. */
    private fun payOff(group: List<Pair<Long, Long>>): List<Settlement> {
        val left = LinkedHashMap(group.toMap())
        return buildList {
            while (left.isNotEmpty()) {
                val from = left.minBy { it.value }
                val to = left.maxBy { it.value }
                val amount = minOf(-from.value, to.value)
                add(Settlement(from.key, to.key, amount))
                listOf(from.key to amount, to.key to -amount).forEach { (person, change) ->
                    val rest = left.getValue(person) + change
                    if (rest == 0L) left.remove(person) else left[person] = rest
                }
            }
        }
    }
}
