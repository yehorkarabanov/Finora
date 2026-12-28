package com.yehor.finora.designsystem.nothing.chart

import com.yehor.finora.designsystem.chart.WavePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DotThreadTest {

    @Test
    fun `dots follow the line around its corner at one distance`() {
        val dots = threadDots(listOf(listOf(WavePoint(0f, 0f), WavePoint(6f, 0f), WavePoint(6f, 14f))), step = 4f)
        assertEquals(listOf(WavePoint(0f, 0f), WavePoint(4f, 0f), WavePoint(6f, 2f), WavePoint(6f, 6f), WavePoint(6f, 10f)), dots)
    }

    @Test
    fun `nothing is drawn in a gap or without a line`() {
        val dots = threadDots(listOf(listOf(WavePoint(0f, 0f), WavePoint(8f, 0f)), listOf(WavePoint(40f, 0f), WavePoint(48f, 0f))), step = 4f)
        assertTrue("$dots", dots.none { it.x > 8f && it.x < 40f })
        assertEquals(emptyList<WavePoint>(), threadDots(emptyList(), step = 4f))
        assertEquals(emptyList<WavePoint>(), threadDots(listOf(listOf(WavePoint(3f, 3f))), step = 4f))
        assertEquals(listOf(WavePoint(0f, 0f)), threadDots(listOf(listOf(WavePoint(0f, 0f), WavePoint(0f, 0f), WavePoint(5f, 0f))), step = 4f))
    }
}
