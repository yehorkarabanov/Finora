package com.yehor.finora.designsystem.nothing.dots

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Another colour going through a drawing of dots. */
@OptIn(ExperimentalCoroutinesApi::class)
class DotRecolourTest {
    private val clock = BroadcastFrameClock()
    private var ms = 0L
    private val places = (0..10).map { it / 10f }
    private val dots = DotRecolour(Color.Red)

    private fun TestScope.go(color: Color, play: Boolean = true) {
        dots.to(color, CoroutineScope(backgroundScope.coroutineContext + clock), play)
        runCurrent()
    }

    private fun TestScope.frames(count: Int) = repeat(count) {
        clock.sendFrame(ms * 1_000_000)
        ms += 10
        runCurrent()
    }

    private fun assertAll(color: Color) = places.forEach {
        assertEquals("$it", color, dots.color(it))
        assertEquals("$it", 1f, dots.swell(it), 0f)
    }

    @Test
    fun `it goes from the circle outwards and every dot swells on the way`() = runTest {
        go(Color.Blue)
        assertAll(Color.Red)
        val largest = FloatArray(places.size)
        repeat(62) { frame ->
            frames(1)
            places.forEachIndexed { index, late -> largest[index] = maxOf(largest[index], dots.swell(late)) }
            if (frame == 26) {
                assertEquals(Color.Blue, dots.color(0f))
                assertEquals(Color.Red, dots.color(1f))
            }
        }
        assertAll(Color.Blue)
        assertTrue("${largest.toList()}", largest.all { it in 1.3f..1.4001f })
    }

    @Test
    fun `colours chosen one after another make no dot jump and leave nothing behind`() = runTest {
        fun seen() = places.map { dots.color(it) }
        go(Color.Blue)
        listOf(Color.Green, Color.Red, Color.Blue, Color.Yellow).forEach { next ->
            frames(12)
            val before = seen()
            go(next)
            assertEquals(before, seen())
            places.forEach { assertTrue(dots.swell(it) <= 1.4001f) }
        }
        frames(62)
        assertAll(Color.Yellow)
    }

    @Test
    fun `without a wave it is there at once, also over one that is running`() = runTest {
        go(Color.Blue)
        frames(20)
        go(Color.Green, play = false)
        assertAll(Color.Green)
        frames(62)
        assertAll(Color.Green)
    }

    @Test
    fun `the same colour again starts nothing`() = runTest {
        go(Color.Red)
        frames(10)
        assertAll(Color.Red)
    }
}
