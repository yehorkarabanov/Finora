package com.yehor.finora.designsystem.component.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BarFoldTest {
    private val logic = BarFoldLogic(slack = 8f, start = 12f)
    private var folded = false
    private var offset = 100f

    private fun move(delta: Float): Boolean {
        offset += delta
        folded = logic.next(folded, offset, delta)
        return folded
    }

    @Test
    fun `it folds after 8 in one go`() {
        assertFalse(move(5f))
        assertTrue(move(4f))
    }

    @Test
    fun `there and back again does not fold it`() {
        assertFalse(move(5f))
        assertFalse(move(-5f))
        assertFalse(move(5f))
    }

    @Test
    fun `it stays open at the top of a list`() {
        offset = 0f
        repeat(4) { assertFalse(move(3f)) }
        assertTrue(move(1f))
    }

    @Test
    fun `9 up open it again`() {
        folded = true
        assertTrue(move(-5f))
        assertFalse(move(-4f))
    }

    @Test
    fun `at the top it is open`() {
        folded = true
        offset = 3f
        assertFalse(move(-3f))
    }
}
