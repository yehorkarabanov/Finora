package com.yehor.finora.designsystem.nothing.chart

import androidx.compose.ui.graphics.compositeOver
import com.yehor.finora.designsystem.theme.FinoraStyle
import com.yehor.finora.designsystem.theme.contrastRatio
import com.yehor.finora.domain.model.StyleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which dots of a board are lit. */
class BoardGeometryTest {

    @Test
    fun `a month has a column a day`() {
        val grid = boardGrid(300f, 98f, 31)
        assertEquals(31, grid.columns)
        assertEquals(10, grid.rows)
        assertEquals(9.8f, grid.step, 0.001f)
    }

    @Test
    fun `few points stand apart on a full grid`() {
        val grid = boardGrid(300f, 98f, 7)
        assertEquals(9.7f, grid.step, 0.001f)
        assertEquals(31, grid.columns)
        val board = board(List(7) { 10L }, grid, includeZero = true)
        assertEquals(31, board.columns.size)
        assertEquals(listOf(0, 5, 10, 15, 20, 25, 30), board.columns.indices.filter { board.columns[it] != null })
        assertEquals(List(7) { it }, board.columns.filterNotNull().map { it.point })
    }

    @Test
    fun `many points share columns`() {
        val grid = boardGrid(300f, 98f, 365)
        assertEquals(7f, grid.step, 0.001f)
        assertEquals(43, grid.columns)
        val board = board(List(365) { it.toLong() }, grid, includeZero = true)
        assertTrue(board.columns.all { it != null })
        assertEquals(364, board.columns.last()!!.point)
    }

    @Test
    fun `no room is no board`() {
        for (grid in listOf(boardGrid(0f, 98f, 31), boardGrid(300f, 0f, 31))) {
            assertEquals(0 to 0, grid.columns to grid.rows)
            assertEquals(emptyList<BoardColumn?>(), board(listOf<Long?>(1L, 2L), grid, includeZero = true).columns)
        }
    }

    @Test
    fun `any money lights a dot`() {
        assertEquals(listOf(0, 1, 1, 8, null), lit(listOf(0, 100, 1, 800, null)))
        assertEquals(0, nine(listOf(0, 100, 1, 800, null)).zeroRow)
    }

    @Test
    fun `both sides of zero share the rows`() {
        assertEquals(listOf(6, -2, -1), lit(listOf(300, -100, -1)))
        assertEquals(2, nine(listOf(300, -100, -1)).zeroRow)
        assertEquals(listOf(7, -1), lit(listOf(1000, -1)))
        assertEquals(listOf(-1, 7), lit(listOf(-1, 1000)))
        assertEquals(listOf(-8, 0), lit(listOf(-100, 0)))
        assertEquals(8, nine(listOf(-100, 0)).zeroRow)
    }

    @Test
    fun `without zero the lowest value is one dot`() {
        assertEquals(listOf(1, 9), lit(listOf(5000, 6000)))
        assertNull(nine(listOf(5000, 6000)).zeroRow)
        assertEquals(listOf(1, 9), lit(listOf(-6000, -5000)))
        assertEquals(listOf(5, 5), lit(listOf(500, 500)))
        assertEquals(listOf(4, 8), lit(listOf(400, 800), includeZero = true))
    }

    @Test
    fun `nothing but zeros is the zero row`() {
        assertEquals(listOf(0, 0, 0), lit(listOf(0, 0, 0)))
        assertEquals(0, nine(listOf(0, 0, 0)).zeroRow)
    }

    @Test
    fun `one point is one column`() {
        val board = board(listOf(5L), boardGrid(300f, 98f, 1), includeZero = false)
        assertEquals(1, board.columns.filterNotNull().size)
    }

    @Test
    fun `no values light nothing`() {
        for (values in listOf(emptyList(), listOf<Long?>(null, null))) {
            assertTrue(board(values, boardGrid(300f, 98f, values.size), includeZero = true).columns.all { it == null })
        }
    }

    @Test
    fun `a shared column shows its last value`() {
        val grid = BoardGrid(step = 7f, columns = 3, rows = 9)
        fun points(vararg values: Long?) = board(values.toList(), grid, includeZero = true).columns.map { it?.point }
        // Two points a column.
        assertEquals(listOf(1, 3, 5), points(10, 20, 30, 40, 50, 80))
        assertEquals(listOf(1, 2, 4), points(10, 20, 30, null, 50, null))
        assertEquals(listOf(1, null, 5), points(10, 20, null, null, 50, 80))
    }

    @Test
    fun `the longest amounts do not overflow`() {
        assertEquals(listOf(4, -4), lit(listOf(Long.MAX_VALUE, -Long.MAX_VALUE)))
    }

    @Test
    fun `very little room still has both sides`() {
        for (rows in 1..3) {
            val columns = board(listOf(10, -10), BoardGrid(9f, 2, rows), includeZero = true).columns
            assertTrue("$rows: $columns", columns.all { it!!.lit in -(rows - 1)..(rows - 1) })
        }
    }

    @Test
    fun `the value is the brightest dot`() {
        assertTrue(litAlpha(1, 8) < 0.10f)
        assertEquals(1f, litAlpha(8, 8))
        assertEquals(1f, litAlpha(-3, -3))
        assertEquals((1..8).map { litAlpha(it, 8) }.sorted(), (1..8).map { litAlpha(it, 8) })
    }

    @Test
    fun `older days are quieter`() {
        assertEquals(0.72f, dayFade(0, 30))
        assertEquals(1f, dayFade(30, 30))
        assertEquals(1f, dayFade(0, 0))
    }

    /** What a chart means has to be seen: 3:1 for graphics, on the oldest day too. */
    @Test
    fun `the value of the oldest day stands out from the card`() {
        for (dark in listOf(true, false)) {
            val style = FinoraStyle.of(StyleId.NOTHING, dark)
            val card = style.palette.scheme.surface
            for (color in listOf(style.finance.income, style.finance.expense)) {
                val ratio = contrastRatio(color.copy(alpha = dayFade(0, 30)).compositeOver(card), card)
                assertTrue("dark $dark: $ratio", ratio >= 3f)
            }
        }
    }

    private fun nine(values: List<Long?>, includeZero: Boolean = false) = board(values, BoardGrid(9f, values.size, 9), includeZero)

    private fun lit(values: List<Long?>, includeZero: Boolean = false) = nine(values, includeZero).columns.map { it?.lit }

    /** Without empty dots between them an uneven gap looks like a missing month. */
    @Test
    fun `a few columns stand evenly from edge to edge`() {
        val year = columnGrid(300f, 98f, points = 12)
        assertEquals(12, year.columns)
        assertEquals(294f / 11, year.across, 0.01f)
        assertEquals(boardGrid(300f, 98f, points = 12).step, year.step, 0f)
        assertEquals(boardGrid(300f, 98f, points = 31), columnGrid(300f, 98f, points = 31))
        assertEquals(1, columnGrid(300f, 98f, points = 1).columns)
        assertEquals(0, columnGrid(0f, 98f, points = 12).columns)
    }
}
