package com.yehor.finora.designsystem.nothing.chart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DotColumnsTest {

    private fun columns(vararg values: Long?, markPeak: Boolean = true) = dotColumns(values.toList(), rows = 10, markPeak = markPeak)

    @Test
    fun `the largest day is a full column and any money is a dot`() {
        val columns = columns(1000, 500, 1, 0, null)
        assertEquals(listOf(10, 5, 1, 0, 0), columns.dots)
        assertEquals(0, columns.peak)
    }

    @Test
    fun `of two equal days the earlier is the peak`() = assertEquals(1, columns(5, 900, 900, 2).peak)

    @Test
    fun `without money or without a mark there is no peak`() {
        assertNull(columns(1000, 500, markPeak = false).peak)
        assertNull(columns(0, 0, null).peak)
        assertNull(columns().peak)
        assertEquals(emptyList<Int>(), columns().dots)
        assertEquals(listOf(0, 0, 0), columns(0, 0, null).dots)
    }

    /** More came back than was spent. */
    @Test
    fun `a negative day is an empty one`() = assertEquals(listOf(0, 10), columns(-500, 100).dots)

    @Test
    fun `the longest amounts do not overflow`() = assertEquals(listOf(10, 5), columns(Long.MAX_VALUE, Long.MAX_VALUE / 2).dots)

    /** Two ordinary days together are not the dearest one. */
    @Test
    fun `of days that share a column the largest stands`() {
        assertEquals(listOf(20L, 40L, 80L), columnTops(listOf(10, 20, 40, null, 50, 80), columns = 3))
        assertEquals(listOf(20L, 0L, null), columnTops(listOf(10, 20, 0, null, null, null), columns = 3))
        assertEquals(1, dotColumns(columnTops(listOf(60, 60, 0, 100), columns = 2), rows = 10, markPeak = true).peak)
    }

    @Test
    fun `few days stand apart`() = assertEquals(listOf(1L, null, 2L, null, 3L), columnTops(listOf(1, 2, 3), columns = 5))
}
