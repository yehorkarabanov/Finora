package com.yehor.finora.designsystem.nothing.dots

import com.yehor.finora.designsystem.motion.FinoraMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A drawing of dots that comes on once, and later moves only what changed. */
class DotsAppearTest {

    private val pace = FinoraMotion.Dots.Appear

    @Test
    fun `the last dot is lit when the time is over`() {
        assertEquals(600, pace.wholeMs)
        assertEquals(0f, pace.light(0f, 0f), 0f)
        assertTrue(pace.light(0f, 100f) > 0f)
        assertEquals(0f, pace.light(1f, 100f), 0f)
        assertEquals(1f, pace.light(1f, 600f), 1e-3f)
    }

    @Test
    fun `later dots light up later`() {
        val lights = (0..10).map { pace.light(it / 10f, 300f) }
        assertTrue("$lights", lights.zipWithNext().all { (one, next) -> next <= one })
    }

    @Test
    fun `what was lit and stays lit does not move`() {
        assertEquals(1f, turning(was = true, now = true, light = 0f), 0f)
        assertEquals(0f, turning(was = false, now = false, light = 0.5f), 0f)
        assertEquals(0.25f, turning(was = false, now = true, light = 0.25f), 0f)
        assertEquals(0.75f, turning(was = true, now = false, light = 0.25f), 0f)
    }
}
