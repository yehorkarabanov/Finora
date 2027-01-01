package com.yehor.finora.ui.operations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DayOpeningTest {
    @Test
    fun `rows come one after another, and days a little later`() {
        assertEquals(0f, rowOut(0f, day = 0, row = 0), 0f)
        assertTrue(rowOut(100f, 0, 0) > rowOut(100f, 0, 1))
        assertTrue(rowOut(100f, 0, 0) > rowOut(100f, 1, 0))
        assertEquals(1f, rowOut(300f, 0, 0), 0.001f)
    }

    @Test
    fun `however long a list is, it is open at the end`() {
        assertEquals(1f, rowOut(1_100f, day = 90, row = 90), 0.001f)
        assertEquals(1f, rowLight(1_100f, day = 90, row = 90), 0.001f)
    }

    @Test
    fun `only rows that are expected open, and only once`() {
        val opening = DayOpening()
        val old = listOf(1)
        opening.onRows(old)
        assertFalse("nobody asked", opening.isRunning)
        opening.expect(old)
        opening.onRows(old)
        assertFalse("still the old ones", opening.isRunning)
        opening.onRows(listOf(2))
        assertTrue(opening.isRunning)
        opening.end()
        opening.onRows(listOf(3))
        assertFalse(opening.isRunning)
    }

    @Test
    fun `what has not come out above moves an item up`() {
        val opening = DayOpening().apply { expect(); onRows(listOf(1)) }
        opening.measured(1, day = 0, row = -1, height = 60)
        opening.measured(2, day = 0, row = 0, height = 50)
        opening.measured(3, day = 0, row = 1, height = 50)
        opening.measured(4, day = 1, row = -1, height = 60)
        assertEquals("a date is there from the start", 0f, opening.missingAbove(2), 0f)
        assertEquals(100f, opening.missingAbove(4), 0f)
        assertEquals("the date is the whole card", 0f, opening.seenBelow(1), 0f)
        opening.end()
        assertEquals(0f, opening.missingAbove(4), 0f)
        assertEquals("its two rows, not the next day", 100f, opening.seenBelow(1), 0f)
    }
}
