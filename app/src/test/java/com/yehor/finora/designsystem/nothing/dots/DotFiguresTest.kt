package com.yehor.finora.designsystem.nothing.dots

import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The drawings of dots that stand for nothing but themselves. */
class DotFiguresTest {

    @Test
    fun `one of the three bursts is red`() = assertEquals(60, saluteDots().count { it.red })

    @Test
    fun `the salute stays on its picture`() = assertTrue(saluteDots().all { it.x in 0f..280f && it.y in 0f..230f })

    @Test
    fun `the cloud leaves room for its circle`() = assertTrue(cloudDots(188f).all { hypot(it.x - 94f, it.y - 94f) in 37f..94f })

    @Test
    fun `the cloud is densest at its circle`() {
        val byDistance = cloudDots(188f).sortedBy { hypot(it.x - 94f, it.y - 94f) }
        assertTrue(byDistance.zipWithNext().all { (near, far) -> near.radius >= far.radius && near.alpha >= far.alpha && near.late <= far.late })
    }

    @Test
    fun `the arch grows downwards and has a sun`() {
        val dots = archDots(300f, 282f, 10f)
        assertTrue(dots.any { it.red })
        assertTrue(dots.filterNot { it.red }.groupBy { it.y }.toSortedMap().values.map { it.first().radius }.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun `every drawing begins at once and ends in time`() = listOf(saluteDots(), cloudDots(188f), archDots(234f, 176f)).forEach { dots ->
        assertTrue(dots.all { it.late in 0f..1f })
        assertTrue(dots.any { it.late < 0.1f })
    }
}
