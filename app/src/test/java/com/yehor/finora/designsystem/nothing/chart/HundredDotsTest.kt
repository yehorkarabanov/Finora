package com.yehor.finora.designsystem.nothing.chart

import androidx.compose.ui.graphics.Color
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

class HundredDotsTest {

    @Test
    fun `a dot is a percent`() = assertEquals(listOf(38, 23, 13, 13, 6, 7), hundredDots(listOf(38f, 23f, 13f, 13f, 6f, 7f)))

    @Test
    fun `what is left over goes to the largest remainder, then to the earlier part`() {
        assertEquals(listOf(34, 33, 33), hundredDots(listOf(1f, 1f, 1f)))
        assertEquals(listOf(100, 0), hundredDots(listOf(999f, 1f)))
        assertEquals(listOf(16, 17, 67), hundredDots(listOf(16.4f, 16.6f, 67f)))
    }

    @Test
    fun `there are always a hundred`() {
        val random = Random(7)
        repeat(40) {
            val weights = List(random.nextInt(1, 61)) { random.nextFloat() * 1_000_000f }
            val dots = hundredDots(weights)
            assertEquals("$weights", 100, dots.sum())
            assertEquals(weights.size, dots.size)
        }
    }

    @Test
    fun `no weight is no dot`() {
        assertEquals(emptyList<Int>(), hundredDots(emptyList()))
        assertEquals(listOf(0, 0), hundredDots(listOf(0f, 0f)))
        assertEquals(listOf(0, 0, 100), hundredDots(listOf(Float.NaN, -5f, 3f)))
    }

    @Test
    fun `a field takes the colours of its parts in order`() {
        assertEquals(List(75) { Color.Red } + List(25) { Color.Blue }, dotField(listOf(3f to Color.Red, 1f to Color.Blue)))
        assertEquals(emptyList<Color>(), dotField(listOf(0f to Color.Red)))
    }
}
