package com.yehor.finora.designsystem.component.navigation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BarWaveTest {
    private val density = Density(2f)
    private val origin = Offset(200f, 1000f)

    /** A finger [right] and [up] dp from the middle of the upper edge of the tab's circle. */
    private fun picked(right: Float, up: Float) = pickedAction(origin + Offset(right * 2, -up * 2), origin, count = 3, density)

    @Test
    fun `an action is picked where it stands`() {
        assertEquals(0, picked(0f, 32f))
        assertEquals(1, picked(0f, 88f))
        assertEquals(2, picked(0f, 144f))
    }

    @Test
    fun `beside its circle and its word it still is`() {
        assertEquals(0, picked(-60f, 32f))
        assertEquals(0, picked(145f, 32f))
    }

    @Test
    fun `elsewhere nothing is`() {
        assertNull("on the tab", picked(0f, -24f))
        assertNull("far to the right", picked(160f, 32f))
        assertNull("far to the left", picked(-70f, 32f))
        assertNull("above all", picked(0f, 180f))
    }

    @Test
    fun `the wave is brightest on its ring`() {
        val ring = (1..999).maxBy { waveLight(it.toFloat(), reach = 1000f, progress = 0.3f, density) }
        assertTrue("$ring", ring in 500..580)
        assertEquals(0f, waveLight(ring + 400f, reach = 1000f, progress = 0.3f, density), 0.03f)
    }

    @Test
    fun `it is gone at the end and never too bright`() {
        for (far in 0..1000 step 10) {
            assertEquals(0f, waveLight(far.toFloat(), 1000f, 1f, density), 0f)
            for (at in 0..10) assertTrue(waveLight(far.toFloat(), 1000f, at / 10f, density) in 0f..1f)
        }
    }
}
