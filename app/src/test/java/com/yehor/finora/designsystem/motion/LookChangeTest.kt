package com.yehor.finora.designsystem.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class LookChangeTest {
    private val step = 15f
    private val far = 900f
    private val full = 0.74f * step

    private fun radius(ms: Float, distance: Float) = holeRadius(ms, distance, far, step)

    @Test
    fun `at first the old look is whole`() {
        assertEquals(0f, radius(0f, 0f), 0f)
        assertEquals(0f, radius(0f, far), 0f)
    }

    @Test
    fun `under the finger a hole is full first`() = assertEquals(full, radius(330f, 0f), 0.01f)

    @Test
    fun `the far corner comes last`() {
        assertEquals(0f, radius(430f, far), 0f)
        assertEquals(full, radius(760f, far), 0.01f)
    }

    @Test
    fun `a hole never shrinks`() {
        for (distance in listOf(0f, 200f, far)) {
            val radii = (0..800 step 10).map { radius(it.toFloat(), distance) }
            assertTrue(radii.zipWithNext().all { (before, after) -> after >= before })
        }
    }

    /** The middle of four holes is the last place to be uncovered. */
    @Test
    fun `full holes leave nothing between them`() = assertTrue(full > step * sqrt(2f) / 2)

    @Test
    fun `a page of no size opens at once`() = assertEquals(full, holeRadius(330f, 0f, 0f, step), 0.01f)
}
