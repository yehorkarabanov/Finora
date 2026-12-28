package com.yehor.finora.designsystem.nothing.dots

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What stays on an account and what moves, as 28 dots. */
class BalanceStripTest {

    @Test
    fun `the owner's example`() = assertEquals(StripDots(23, 5), stripDots(31_200, -5_445))

    @Test
    fun `a tiny amount has a dot`() = assertEquals(StripDots(27, 1), stripDots(100_000_000, -1))

    @Test
    fun `almost everything leaves one dot`() = assertEquals(StripDots(1, 27), stripDots(10_000, -9_999))

    @Test
    fun `everything is all red`() = assertEquals(StripDots(0, 28), stripDots(10_000, -10_000))

    @Test
    fun `below zero is all red`() = assertEquals(StripDots(0, 28), stripDots(10_000, -10_001))

    @Test
    fun `money that arrives`() = assertEquals(StripDots(27, 1), stripDots(421_840, 5_445))

    @Test
    fun `the first money on an account is all green`() = assertEquals(StripDots(0, 28), stripDots(0, 5_000))

    @Test
    fun `nothing moves, or the account starts below zero`() {
        assertNull(stripDots(5_000, 0))
        assertNull(stripDots(-1, 5_000))
    }

    @Test
    fun `the largest amounts do not overflow`() = assertEquals(StripDots(14, 14), stripDots(Long.MAX_VALUE / 2, Long.MAX_VALUE / 2))
}
