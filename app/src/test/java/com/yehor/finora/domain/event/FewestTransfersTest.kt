package com.yehor.finora.domain.event

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FewestTransfersTest {
    private fun settle(vararg balances: Long) = FewestTransfers.settle(balances.withIndex().associate { (i, amount) -> i.toLong() to amount })

    private fun List<Settlement>.applied(count: Int): List<Long> = List(count) { person ->
        sumOf { (from, to, amount) -> if (to == person.toLong()) amount else if (from == person.toLong()) -amount else 0L }
    }

    @Test
    fun `nobody owes anything`() {
        assertEquals(emptyList<Settlement>(), settle())
        assertEquals(emptyList<Settlement>(), settle(0, 0, 0))
    }

    @Test
    fun `whoever owes the most pays whoever gets the most`() {
        // The New Year: I get 216 and Vadym 36, the others owe 84 each.
        assertEquals(
            listOf(Settlement(2, 0, 84), Settlement(3, 0, 84), Settlement(4, 0, 48), Settlement(4, 1, 36)),
            settle(216, 36, -84, -84, -84),
        )
    }

    @Test
    fun `people who are even among themselves need one payment less`() {
        // Largest to largest alone would need three: 5 to 6, then 1 and 4 for the rest.
        val payments = settle(6, -5, 5, -6)
        assertEquals(setOf(Settlement(3, 0, 6), Settlement(1, 2, 5)), payments.toSet())
        assertEquals(3, settle(9, 4, -6, -3, -4).size)
    }

    @Test
    fun `everybody ends up even whatever the balances are`() {
        val random = Random(114)
        repeat(300) {
            val some = LongArray(random.nextInt(1, 20)) { random.nextLong(-50, 51) }
            val all = some + -some.sum()
            val payments = settle(*all)
            assertEquals(all.toList(), payments.applied(all.size))
            assertTrue(payments.all { it.amount > 0 && it.from != it.to })
            assertTrue(payments.size <= maxOf(0, all.count { it != 0L } - 1))
        }
    }

    @Test
    fun `large sums don't overflow`() {
        val huge = Long.MAX_VALUE / 4
        assertEquals(listOf(Settlement(1, 0, huge), Settlement(2, 0, huge)), settle(huge * 2, -huge, -huge))
    }
}
