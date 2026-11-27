package com.yehor.finora.designsystem.chart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class WaterfallGeometryTest {
    private fun assertSpan(expectedStart: Float, expectedEnd: Float, actual: WaterfallSpan) {
        assertEquals("start", expectedStart, actual.start, 1e-4f)
        assertEquals("end", expectedEnd, actual.end, 1e-4f)
    }

    @Test fun positiveFlow() {
        val l = waterfallLayout(
            listOf(21870L, 18400L, 2000L, -14959L, -3000L, 24311L),
            listOf(
                WaterfallKind.TOTAL, WaterfallKind.DELTA, WaterfallKind.DELTA,
                WaterfallKind.DELTA, WaterfallKind.DELTA, WaterfallKind.TOTAL,
            ),
        )
        assertEquals(6, l.spans.size)
        assertSpan(0f, .5174f, l.spans[0])
        assertSpan(.5174f, .9527f, l.spans[1])
        assertSpan(.9527f, 1f, l.spans[2])
        assertSpan(.6461f, 1f, l.spans[3])
        assertSpan(.5751f, .6461f, l.spans[4])
        assertSpan(0f, .5751f, l.spans[5])
        assertNull(l.zero)
    }

    @Test fun crossesZero() {
        val l = waterfallLayout(
            listOf(-500L, 1000L, -200L, 300L),
            listOf(WaterfallKind.TOTAL, WaterfallKind.DELTA, WaterfallKind.DELTA, WaterfallKind.TOTAL),
        )
        assertSpan(0f, .5f, l.spans[0])
        assertSpan(0f, 1f, l.spans[1])
        assertSpan(.8f, 1f, l.spans[2])
        assertSpan(.5f, .8f, l.spans[3])
        assertEquals(.5f, l.zero!!, 1e-4f)
    }

    @Test fun allNegative() {
        val l = waterfallLayout(
            listOf(-100L, -50L, -150L),
            listOf(WaterfallKind.TOTAL, WaterfallKind.DELTA, WaterfallKind.TOTAL),
        )
        assertSpan(.3333f, 1f, l.spans[0])
        assertSpan(0f, .3333f, l.spans[1])
        assertSpan(0f, 1f, l.spans[2])
        assertNull(l.zero)
    }

    @Test fun zeroDeltaIsEmpty() {
        val l = waterfallLayout(
            listOf(100L, 0L),
            listOf(WaterfallKind.TOTAL, WaterfallKind.DELTA),
        )
        assertEquals(l.spans[1].start, l.spans[1].end, 0f)
    }

    @Test fun allZero() {
        val l = waterfallLayout(listOf(0L, 0L), listOf(WaterfallKind.TOTAL, WaterfallKind.TOTAL))
        assertSpan(0f, 0f, l.spans[0])
        assertSpan(0f, 0f, l.spans[1])
        assertNull(l.zero)
    }

    @Test fun totalResetsRunning() {
        val l = waterfallLayout(
            listOf(100L, 50L, 0L, 20L),
            listOf(WaterfallKind.TOTAL, WaterfallKind.DELTA, WaterfallKind.TOTAL, WaterfallKind.DELTA),
        )
        assertSpan(0f, 20f / 150f, l.spans[3])
    }

    @Test fun mismatchedSizesThrow() {
        assertThrows(IllegalArgumentException::class.java) {
            waterfallLayout(listOf(1L, 2L), listOf(WaterfallKind.TOTAL))
        }
    }
}
