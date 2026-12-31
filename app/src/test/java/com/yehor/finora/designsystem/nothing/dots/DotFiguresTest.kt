package com.yehor.finora.designsystem.nothing.dots

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.round
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The drawings of dots that stand for nothing but themselves. */
class DotFiguresTest {

    @Test
    fun `one of the three bursts is red`() = assertEquals(60, saluteDots().count { it.red })

    @Test
    fun `the salute stays on its picture`() = assertTrue(saluteDots().all { it.x in 0f..280f && it.y in 0f..230f })

    private fun cloudDots(x: Float, y: Float) = buildList {
        forEachCloudDot(188f, x, y) { dotX, dotY, radius, alpha, late -> add(PlacedDot(dotX, dotY, radius, alpha, late = late)) }
    }

    private fun away(dot: PlacedDot) = hypot(dot.x - 94f, dot.y - 94f)

    /** Wherever the page has its dots: a cloud at every 1.5dp of a step, far before it and far after it, and the one of a sheet. */
    private val places = (0..7).flatMap { x -> (0..7).map { y -> 1.5f * x - 240f to 1.5f * y + 60f } } + (100f to 100f)

    /** How far [at] is from the nearest dot of a line that has one at [first]. */
    private fun off(at: Float, first: Float) = ((at - first) / 12f).let { abs(it - round(it)) * 12f }

    @Test
    fun `no dot of the cloud touches its circle, nor while a colour goes through it`() = places.forEach { (x, y) ->
        val dots = cloudDots(x, y)
        assertTrue(dots.isNotEmpty() && dots.all { away(it) - 1.4f * it.radius > 37f })
    }

    @Test
    fun `the cloud stands on the dots of the page and in the middle between them`() = places.forEach { (x, y) ->
        val (own, between) = cloudDots(x, y).partition { off(it.x, x) < 0.01f }
        assertTrue(own.all { off(it.y, y) < 0.01f })
        assertTrue(between.all { abs(off(it.x, x) - 6f) < 0.01f && abs(off(it.y, y) - 6f) < 0.01f })
        assertTrue(own.maxOf { it.radius } > 3f)
        assertTrue(between.isNotEmpty() && between.maxOf { it.radius } < 1.56f)
    }

    @Test
    fun `no dot of the page is left out of the light`() {
        val (x, y) = places[13]
        val all = (0 until 40).flatMap { row -> (0 until 40).map { x + 12f * it to y - 240f + 12f * row } }
            .count { (dotX, dotY) -> dotX in 0f..188f && dotY in 0f..188f && cloudLight(hypot(dotX - 94f, dotY - 94f)) >= 0.03f }
        assertEquals(all, cloudDots(x, y).count { off(it.x, x) < 0.01f })
    }

    @Test
    fun `the cloud is strongest a little way off its circle and goes out into the page`() {
        assertTrue(generateSequence(37f) { it + 0.5f }.takeWhile { it < 100f }.maxBy(::cloudLight) in 48f..54f)
        assertEquals(0f, cloudLight(38f), 0f)
        assertEquals(0f, cloudLight(100f), 0f)
        places.forEach { (x, y) -> assertTrue(cloudDots(x, y).filter { away(it) > 88f }.all { it.radius < 1.6f && it.alpha < 0.25f }) }
    }

    @Test
    fun `the circle of a sheet is in the middle of four dots`() {
        val dots = cloudDots(100f, 100f)
        val spots = dots.map { round(it.x * 10) to round(it.y * 10) }.toSet()
        assertEquals(dots.size, spots.size)
        assertTrue(spots.all { (x, y) -> (1880f - x to y) in spots && (y to x) in spots })
    }

    @Test
    fun `the arch grows downwards and has a sun`() {
        val dots = archDots(300f, 282f, 10f)
        assertTrue(dots.any { it.red })
        assertTrue(dots.filterNot { it.red }.groupBy { it.y }.toSortedMap().values.map { it.first().radius }.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun `every drawing begins at once and ends in time`() = listOf(saluteDots(), cloudDots(0f, 0f), archDots(234f, 176f)).forEach { dots ->
        assertTrue(dots.all { it.late in 0f..1f })
        assertTrue(dots.any { it.late < 0.15f })
    }
}
