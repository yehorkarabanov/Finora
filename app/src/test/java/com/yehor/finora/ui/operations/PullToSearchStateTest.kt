package com.yehor.finora.ui.operations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PullToSearchStateTest {
    private fun state() = PullToSearchState(thresholdPx = 64f)

    @Test
    fun pullBelowThresholdDoesNotTrigger() {
        val s = state()
        s.onOverscroll(63f, true)
        assertFalse(s.release())
    }

    @Test
    fun pullAtThresholdTriggers() {
        val s = state()
        s.onOverscroll(40f, true)
        s.onOverscroll(24f, true)
        assertTrue(s.armed)
        assertTrue(s.release())
        assertEquals(0f, s.pullPx, 0f)
    }

    @Test
    fun flingOverscrollIsIgnored() {
        val s = state()
        s.onOverscroll(200f, fromUser = false)
        assertEquals(0f, s.pullPx, 0f)
        assertFalse(s.release())
    }

    @Test
    fun pushingBackDisarms() {
        val s = state()
        s.onOverscroll(80f, true)
        s.onPushBack(-30f)
        assertEquals(50f, s.pullPx, 0f)
        assertFalse(s.release())
    }

    @Test
    fun pushBackNeverGoesNegative() {
        val s = state()
        s.onPushBack(-30f)
        assertEquals(0f, s.pullPx, 0f)
    }
}
