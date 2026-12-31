package com.yehor.finora.designsystem.chart

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShadesTest {
    private val ink = Color.White

    @Test
    fun `a colour of its own stays as it is`() = assertEquals(listOf(Color.Red, Color.Blue), shades(listOf(Color.Red, Color.Blue), ink))

    @Test
    fun `up to three begin with the colour itself and fade`() = (2..3).forEach { count ->
        val shades = shades(List(count) { Color.Red }, ink)
        assertEquals(Color.Red, shades.first())
        assertEquals(shades.map { it.alpha }.sortedDescending(), shades.map { it.alpha })
        assertEquals(count, shades.distinct().size)
    }

    @Test
    fun `more begin beyond it and all differ`() = (4..8).forEach { count ->
        val shades = shades(List(count) { Color.Red }, ink)
        assertNotEquals(Color.Red, shades.first())
        assertEquals(count, shades.distinct().size)
        assertTrue(shades.last().alpha > 0.4f)
    }

    @Test
    fun `only those of one colour share it`() {
        val shades = shades(listOf(Color.Red, Color.Blue, Color.Red), ink)
        assertEquals(listOf(Color.Red, Color.Blue), shades.take(2))
        assertTrue(shades[2].alpha < 1f)
    }

    @Test
    fun `picking again lets go`() {
        val pick = PartPick()
        pick.toggle("a")
        pick.toggle("b")
        assertEquals("b", pick.key)
        pick.toggle("b")
        assertNull(pick.key)
    }
}
