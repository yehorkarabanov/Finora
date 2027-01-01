package com.yehor.finora.designsystem.nothing.bar

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.navigation.BarAction
import com.yehor.finora.designsystem.component.navigation.menuRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PickedRowTest {
    private val rows = intArrayOf(56, 72, 56)
    private fun at(up: Float) = pickedRow(up, rows, gap = 4)

    @Test
    fun `on the tabs nothing is picked`() {
        assertNull(at(-30f))
        assertNull(at(0f))
    }

    @Test
    fun `the nearest row starts right over the tabs`() {
        assertEquals(0, at(1f))
        assertEquals(0, at(60f))
    }

    @Test
    fun `a taller row is as high as it is`() {
        assertEquals(1, at(61f))
        assertEquals(1, at(136f))
        assertEquals(2, at(137f))
    }

    @Test
    fun `above the top row nothing is picked`() {
        assertEquals(2, at(196f))
        assertNull(at(197f))
    }

    @Test
    fun `of several side by side the one under the finger is picked`() {
        assertEquals(0, pickedPlace(0f, 400f, 4))
        assertEquals(1, pickedPlace(150f, 400f, 4))
        assertEquals(3, pickedPlace(399f, 400f, 4))
    }

    @Test
    fun `past the ends of a row it is the last one there`() {
        assertEquals(0, pickedPlace(-50f, 400f, 4))
        assertEquals(3, pickedPlace(900f, 400f, 4))
        assertEquals(0, pickedPlace(900f, 400f, 1))
    }

    @Test
    fun `those beside each other share a row`() {
        fun action(beside: Boolean) = BarAction("", ImageVector.Builder("", 1.dp, 1.dp, 1f, 1f).build(), beside = beside) {}
        assertEquals(listOf(listOf(0, 1), listOf(2), listOf(3)), listOf(action(true), action(true), action(false), action(false)).menuRows())
        assertEquals(listOf(listOf(0), listOf(1)), listOf(action(false), action(true)).menuRows())
    }

    @Test
    fun `without rows nothing is picked`() = assertNull(pickedRow(10f, intArrayOf(), 4))
}
