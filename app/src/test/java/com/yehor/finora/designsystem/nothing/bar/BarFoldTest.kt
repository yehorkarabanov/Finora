package com.yehor.finora.designsystem.nothing.bar

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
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

    /** A list that is still flinging when a tab is held must not take the menu's width away. */
    @Test
    fun `a list does not fold it while a tab is held`() {
        var held = true
        val fold = BarFold(slack = 8f, start = 12f).also { it.held = { held } }
        fun scroll() = fold.connection.onPostScroll(Offset(0f, -100f), Offset.Zero, NestedScrollSource.SideEffect)
        scroll()
        assertFalse(fold.folded)
        held = false
        scroll()
        assertTrue(fold.folded)
    }
}
