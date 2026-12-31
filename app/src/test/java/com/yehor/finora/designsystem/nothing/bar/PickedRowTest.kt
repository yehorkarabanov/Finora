package com.yehor.finora.designsystem.nothing.bar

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
    fun `without rows nothing is picked`() = assertNull(pickedRow(10f, intArrayOf(), 4))
}
