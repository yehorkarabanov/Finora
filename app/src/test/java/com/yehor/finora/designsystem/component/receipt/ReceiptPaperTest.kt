package com.yehor.finora.designsystem.component.receipt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where the holes between the parts of a receipt are. */
class ReceiptPaperTest {

    @Test
    fun `a hole is in the middle and the others are a step apart`() =
        assertEquals(listOf(16f, 28f, 40f, 52f, 64f), holeCenters(width = 80f, step = 12f, radius = 3.4f).filter { it in 10f..70f })

    @Test
    fun `the row is the same from both sides`() {
        val centers = holeCenters(321f, 12f, 3.4f)
        assertEquals(centers, centers.map { 321f - it }.reversed())
    }

    @Test
    fun `a hole cut by the edge is there, one outside is not`() {
        val centers = holeCenters(320f, 12f, 3.4f)
        assertTrue(centers.all { it > -3.4f && it < 323.4f })
        assertEquals(4f, centers.first(), 0.01f)
    }

    @Test
    fun `no width, no holes`() = assertEquals(emptyList<Float>(), holeCenters(0f, 12f, 3.4f))
}
