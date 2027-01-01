package com.yehor.finora.ui.operations

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DayJumpTest {
    private fun day(of: Int) = LocalDate.of(2026, 12, of)

    @Test
    fun `a day with operations is shown itself`() = assertEquals(day(14), nearestDay(day(14), day(13), day(14)))

    @Test
    fun `an empty day gives way to the nearest one`() {
        assertEquals(day(12), nearestDay(day(14), day(12), day(20)))
        assertEquals(day(15), nearestDay(day(14), day(2), day(15)))
    }

    @Test
    fun `of two as near it is the earlier`() = assertEquals(day(12), nearestDay(day(14), day(12), day(16)))

    @Test
    fun `past the ends of the list it is the last one there`() {
        assertEquals(day(3), nearestDay(day(1), null, day(3)))
        assertEquals(day(30), nearestDay(day(31), day(30), null))
        assertNull(nearestDay(day(14), null, null))
    }
}
