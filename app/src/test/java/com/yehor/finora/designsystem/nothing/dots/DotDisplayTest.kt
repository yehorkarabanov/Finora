package com.yehor.finora.designsystem.nothing.dots

import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** An amount on one grid of equal dots. */
class DotDisplayTest {

    private fun DisplayGrid.xs(): List<Int> = (bright + dim).map { it.x }

    private fun Set<IntOffset>.columns(): IntRange = minOf { it.x }..maxOf { it.x }

    @Test
    fun `a short amount stands in the middle of 45 columns`() {
        val grid = displayGrid("−", "54.45", "$")!!
        val xs = grid.xs()
        assertEquals(45, grid.columns)
        assertTrue(abs(xs.min() - (44 - xs.max())) <= 1)
    }

    @Test
    fun `a long amount makes the grid finer and keeps two columns at each side`() {
        val grid = displayGrid("−", "123,456,789,012.45", "$")!!
        val xs = grid.xs()
        assertTrue(grid.columns > 45)
        assertEquals(2, xs.min())
        assertEquals(grid.columns - 3, xs.max())
    }

    @Test
    fun `sign and whole number are bright, decimals and symbol are dim`() {
        val grid = displayGrid("−", "54.45", "$")!!
        val whole = DotMatrix.layout("−54")!!
        val rest = DotMatrix.layout(".45$")!!
        assertEquals(whole.dots.size, grid.bright.size)
        assertEquals(rest.dots.size, grid.dim.size)
        // One column between the last bright character and the point.
        assertEquals(grid.bright.columns().last + 2, grid.dim.columns().first)
        assertEquals(whole.columns, grid.bright.columns().count())
        assertNull(grid.written)
    }

    @Test
    fun `no decimals`() {
        val grid = displayGrid("−", "5 000", "¥")!!
        assertEquals(emptySet<IntOffset>(), grid.dim)
        assertEquals("¥", grid.written?.first)
    }

    @Test
    fun `a symbol without a drawing keeps its columns free`() {
        val grid = displayGrid("+", "5 000", "CHF", symbolColumns = 14)!!
        val (symbol, columns) = grid.written!!
        assertEquals("CHF", symbol)
        assertEquals(14, columns.count())
        assertTrue(columns.first >= 0 && columns.last < grid.columns)
        assertTrue(grid.xs().none { it in columns })
        // The gap before it is as wide as between two characters.
        assertEquals(grid.bright.columns().last + 2, columns.first)
    }

    @Test
    fun `a long written symbol makes the grid finer too`() {
        val grid = displayGrid("−", "1,234,567.50", "CHF", symbolColumns = 20)!!
        assertEquals(grid.columns - 3, grid.written!!.second.last)
        assertEquals(2, grid.xs().min())
    }

    @Test
    fun `an empty amount is a zero`() {
        val grid = displayGrid("", "0", "")!!
        assertEquals(5, grid.xs().distinct().size)
        assertEquals(DotMatrix.layout("0")!!.dots.size, grid.bright.size)
    }

    @Test
    fun `the figure stands between two empty rows`() {
        val grid = displayGrid("−", "1234567890.50", "zł")!!
        val rows = (grid.bright + grid.dim).map { it.y }
        assertEquals(2, rows.min())
        assertEquals(DISPLAY_ROWS - 3, rows.max())
        assertNotNull(grid.dim)
        assertNull(grid.written)
    }

    @Test
    fun `a number the dots cannot spell has no grid`() = assertNull(displayGrid("−", "1’234.50", "CHF"))
}
