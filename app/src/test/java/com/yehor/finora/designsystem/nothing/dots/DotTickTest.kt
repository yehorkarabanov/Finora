package com.yehor.finora.designsystem.nothing.dots

import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.theme.nothing.DOT_STEP
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The tick of a page where all is done, and the wave around it. */
class DotTickTest {
    private val whole = FinoraMotion.Dots.Tick.wholeMs.toFloat()

    @Test
    fun `ten dots at even distances`() {
        val dots = tickDots()
        assertEquals(10, dots.size)
        dots.zipWithNext { a, b -> assertEquals(11.31f, (b - a).getDistance(), 0.01f) }
    }

    @Test
    fun `its ends and its corner are dots of the page`() =
        listOf(0, 3, 9).map { tickDots()[it] }.forEach {
            assertEquals(0f, it.x % DOT_STEP, 0.001f)
            assertEquals(0f, it.y % DOT_STEP, 0.001f)
        }

    @Test
    fun `the wave leaves the dots next to the tick alone`() {
        val halo = haloDots()
        assertTrue(halo.isNotEmpty())
        halo.forEach { dot ->
            assertTrue("${dot.away}", dot.away in 14f..135f)
            assertTrue(tickDots().all { (it - dot.at).getDistance() >= 14f })
        }
        assertEquals("no dot twice", halo.size, halo.map { it.at }.toSet().size)
    }

    @Test
    fun `a dot is weaker the further away it is`() {
        val halo = haloDots().sortedBy { it.away }
        halo.zipWithNext { near, far -> assertTrue(near.alpha >= far.alpha && near.radius >= far.radius) }
        assertTrue(halo.first().alpha <= 0.34f)
    }

    @Test
    fun `the tick is lit in half a second, dot after dot`() {
        assertEquals(0f, tickLight(9, 300f), 0f)
        assertEquals(1f, tickLight(0, 200f), 0f)
        assertEquals(1f, tickLight(9, 515f), 0f)
    }

    @Test
    fun `the wave comes and a tenth of it stays`() {
        assertEquals(0f, haloLight(14f, 200f), 0f)
        assertEquals(1f, haloLight(14f, 220f + 0.35f * 850f), 0.001f)
        haloDots().forEach { assertEquals(0.1f, haloLight(it.away, whole), 0.001f) }
    }

    @Test
    fun `the closest dot of the page`() {
        assertEquals(6f, nearestDot(0f, 12f), 0f)
        assertEquals(6f, nearestDot(11.9f, 12f), 0f)
        assertEquals(18f, nearestDot(12.1f, 12f), 0f)
    }
}
