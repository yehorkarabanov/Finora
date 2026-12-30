package com.yehor.finora.designsystem.nothing.bar

import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BarWaveTest {
    private val density = Density(2f)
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
