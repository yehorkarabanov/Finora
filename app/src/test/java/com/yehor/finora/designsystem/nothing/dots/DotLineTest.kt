package com.yehor.finora.designsystem.nothing.dots

import org.junit.Assert.assertEquals
import org.junit.Test

/** Parts of a whole as one line of dots. */
class DotLineTest {

    @Test
    fun `three equal parts`() = assertEquals(listOf(10, 10, 10), lineDots(listOf(1.0, 1.0, 1.0)))

    @Test
    fun `the largest remainders get what is left`() = assertEquals(listOf(20, 7, 3), lineDots(listOf(240.0, 90.0, 36.0)))

    @Test
    fun `a tiny part has a dot, taken from the largest`() = assertEquals(listOf(28, 1, 1), lineDots(listOf(998.0, 1.0, 1.0)))

    @Test
    fun `equal parts pay for the tiny ones together`() = assertEquals(listOf(13, 13, 1, 1, 1, 1), lineDots(listOf(500.0, 500.0, 1.0, 1.0, 1.0, 1.0)))

    @Test
    fun `nothing has no dot`() = assertEquals(listOf(30, 0), lineDots(listOf(5.0, 0.0)))

    @Test
    fun `what is not an amount has no dot`() = assertEquals(listOf(30, 0, 0), lineDots(listOf(5.0, -5.0, Double.NaN)))

    @Test
    fun `more parts than dots get one each`() = assertEquals(List(40) { 1 }, lineDots(List(40) { 1.0 }))

    @Test
    fun `an empty whole is empty`() {
        assertEquals(listOf(0, 0), lineDots(listOf(0.0, 0.0)))
        assertEquals(emptyList<Int>(), lineDots(emptyList()))
    }
}
