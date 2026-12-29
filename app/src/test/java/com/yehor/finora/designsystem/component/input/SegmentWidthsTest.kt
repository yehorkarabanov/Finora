package com.yehor.finora.designsystem.component.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SegmentWidthsTest {

    private fun widths(track: Float, vararg words: Float) = segmentWidths(words.toList(), track, roomy = 12f, tight = 8f, least = 48f)

    @Test
    fun `with room for all the segments are equal`() = assertEquals(listOf(100f, 100f, 100f), widths(300f, 40f, 60f, 30f))

    /** Expenses, Income, Tags, Accounts on a narrow phone. */
    @Test
    fun `a long word takes room from the short ones`() {
        val words = floatArrayOf(65f, 47f, 34f, 63f)
        val segments = widths(280f, *words)!!
        assertEquals(280f, segments.sum(), 0.01f)
        val air = segments.zip(words.toList()) { segment, word -> segment - word }
        air.forEach { assertEquals(air.first(), it, 0.01f) }
        assertTrue("$air", air.all { it >= 16f })
    }

    @Test
    fun `a short word keeps room for a finger`() {
        val segments = widths(300f, 80f, 60f, 10f, 60f)!!
        assertEquals(48f, segments[2], 0.01f)
        assertEquals(300f, segments.sum(), 0.01f)
    }

    @Test
    fun `without air they do not fit`() = assertNull(widths(200f, 65f, 47f, 34f, 63f))

    @Test
    fun `nothing to choose from`() = assertEquals(emptyList<Float>(), widths(200f))
}
