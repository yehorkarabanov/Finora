package com.yehor.finora.designsystem.component.display

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The ring that stands for waiting: the brightest dot goes round, the tail behind it fades. */
class DotRingTest {

    @Test
    fun `the tail fades behind the head`() {
        val lights = (0..11).map { ringLight(dot = (5 - it + 12) % 12, turn = 5f / 12) }
        assertEquals(1f, lights.first(), 1e-3f)
        assertEquals(lights.sortedDescending(), lights)
        assertTrue(lights.last() > 0.1f)
    }

    @Test
    fun `a turn ends where it began`() = (0..11).forEach { assertEquals(ringLight(it, 0f), ringLight(it, 1f), 1e-3f) }
}
