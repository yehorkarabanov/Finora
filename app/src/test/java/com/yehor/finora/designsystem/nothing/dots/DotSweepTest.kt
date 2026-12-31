package com.yehor.finora.designsystem.nothing.dots

import com.yehor.finora.designsystem.motion.FinoraMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A field of dots lights up in a given time, whatever its size: column after column, each from its first row. */
class DotSweepTest {

    private val sizes = listOf(1 to 1, 12 to 7, 31 to 9, 90 to 12, 25 to 4, 2 to 60)

    private val paces = with(FinoraMotion.Dots) { listOf(Board, Stack, Peak, Field, Recolour) }

    @Test
    fun `it is dark at the start and lit at the end`() = forEachSweep { sweep, columns, rows, whole ->
        for (column in 0 until columns) for (row in 0 until rows) {
            assertEquals(0f, sweep.light(column, row, 0f), 0f)
            assertEquals("$column,$row of $columns,$rows", 1f, sweep.light(column, row, whole.toFloat()), 1e-3f)
        }
        assertTrue("the first dot does not wait", sweep.light(0, 0, whole / 3f) > 0f)
    }

    @Test
    fun `later days and higher rows light up later`() = forEachSweep { sweep, columns, rows, whole ->
        for (part in 1..9) {
            val at = whole * part / 10f
            for (row in 0 until rows) assertFalls((0 until columns).map { sweep.light(it, row, at) })
            for (column in 0 until columns) assertFalls((0 until rows).map { sweep.light(column, it, at) })
        }
    }

    @Test
    fun `the most expensive day reddens when all days stand`() {
        val stack = DotSweep(31, 10, FinoraMotion.Dots.Stack)
        val began = FinoraMotion.Dots.PEAK_FROM_MS.toFloat()
        assertEquals(1f, stack.light(30, 9, began), 1e-3f)
        assertEquals(750, FinoraMotion.Dots.PEAK_FROM_MS + FinoraMotion.Dots.Peak.wholeMs)
    }

    private fun assertFalls(lights: List<Float>) = lights.zipWithNext().forEach { (one, next) -> assertTrue("$lights", next <= one + 1e-3f) }

    private fun forEachSweep(check: (DotSweep, Int, Int, Int) -> Unit) =
        paces.forEach { pace -> sizes.forEach { (columns, rows) -> check(DotSweep(columns, rows, pace), columns, rows, pace.wholeMs) } }
}
