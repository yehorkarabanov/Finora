package com.yehor.finora.designsystem.nothing.dots

import org.junit.Assert.assertEquals
import org.junit.Test

/** What one person gets or owes beside the largest difference, as dots to one side of the middle. */
class DotBalanceTest {

    @Test
    fun `the largest fills its side`() {
        assertEquals(12, sideDots(16_200, 16_200))
        assertEquals(-12, sideDots(-16_200, 16_200))
    }

    @Test
    fun `others in proportion`() {
        assertEquals(-3, sideDots(-4_200, 16_200))
        assertEquals(2, sideDots(2_400, 16_200))
    }

    @Test
    fun `a cent has a dot, nothing has none`() {
        assertEquals(1, sideDots(1, 16_200))
        assertEquals(0, sideDots(0, 16_200))
        assertEquals(0, sideDots(0, 0))
    }

    @Test
    fun `more than the largest stays on the line`() = assertEquals(12, sideDots(5_000, 100))
}
