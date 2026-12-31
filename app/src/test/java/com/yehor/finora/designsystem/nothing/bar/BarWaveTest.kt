package com.yehor.finora.designsystem.nothing.bar

import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BarWaveTest {
    private val density = Density(2f)
    @Test
    fun `the wave is brightest on its ring`() {
        val wave = WaveRing(reach = 1000f, progress = 0.3f, density)
        val ring = (1..999).maxBy { wave.light(it.toFloat()) }
        assertTrue("$ring", ring in 500..580)
        assertEquals(0f, wave.light(ring + 400f), 0.03f)
    }

    @Test
    fun `it is gone at the end and never too bright`() {
        for (far in 0..1000 step 10) {
            assertEquals(0f, WaveRing(1000f, 1f, density).light(far.toFloat()), 0f)
            for (at in 0..10) assertTrue(WaveRing(1000f, at / 10f, density).light(far.toFloat()) in 0f..1f)
        }
    }
}
