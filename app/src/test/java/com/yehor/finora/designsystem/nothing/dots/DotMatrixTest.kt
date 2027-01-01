package com.yehor.finora.designsystem.nothing.dots

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Figures drawn as 5×7 dots. What the dots cannot spell is null, and the figure is set in the text font instead. */
class DotMatrixTest {

    private fun layout(text: String) = DotMatrix.layout(text)

    @Test
    fun `every character has its own drawing`() {
        val drawings = "0123456789+−.,%≈$€₴₽złFINRA".map { char ->
            val layout = layout(char.toString())
            assertNotNull("$char", layout)
            assertTrue("$char", layout!!.dots.isNotEmpty())
            layout.dots.toSet() to layout.columns
        }
        assertEquals(drawings.size, drawings.toSet().size)
        // The letter O is the digit.
        assertEquals(layout("0")!!.dots, layout("O")!!.dots)
    }

    @Test
    fun `dots stay inside seven rows and the counted columns`() {
        for (text in listOf("12 345,60", "≈ −1.50 ₴", "FINORA", "$€₴₽zł%+")) {
            val layout = layout(text)!!
            assertTrue(text, layout.dots.all { it.y in 0..6 && it.x in 0 until layout.columns })
            assertEquals(text, layout.columns, layout.dots.maxOf { it.x } + 1)
        }
    }

    @Test
    fun `characters are one column apart`() {
        assertEquals(11, layout("10")!!.columns)
        assertEquals(listOf(0, 7, 12), layout("−5")!!.starts)
        assertEquals(listOf(0, 6, 8, 13), layout("1.5")!!.starts)
        assertEquals(listOf(0, 6, 9, 14), layout("1,5")!!.starts)
    }

    @Test
    fun `a sign keeps away from its number`() {
        assertEquals(listOf(0, 8, 13), layout("+5")!!.starts)
        assertEquals("nothing to keep away from", 5, layout("+")!!.columns)
    }

    @Test
    fun `the sign for about is a quiet part`() {
        assertEquals(listOf("≈ " to true, "+12" to false, ".50" to false), figureParts("≈ +12.50", null)!!.map { it.text to it.quiet })
        assertEquals(listOf(0, 2, 5), figureParts("≈ +12.50", null)!!.map { it.offset })
    }

    @Test
    fun `a space is a gap of three columns`() {
        for (space in listOf(' ', '\u00A0', '\u202F')) {
            val layout = layout("1${space}2")!!
            assertEquals(listOf(0, 6, 9, 14), layout.starts)
            assertEquals(layout("1")!!.dots.size + layout("2")!!.dots.size, layout.dots.size)
        }
    }

    @Test
    fun `a hyphen is a minus`() = assertEquals(layout("−5")!!.dots, layout("-5")!!.dots)

    @Test
    fun `what it cannot spell is null`() {
        assertNull(layout("1’000"))
        assertNull(layout("5 CHF"))
    }

    @Test
    fun `it spells the złoty`() = assertEquals(listOf(0, 6, 9, 15, 20), layout("5 zł")!!.starts)

    @Test
    fun `nothing has no dots`() {
        val layout = layout("")!!
        assertTrue(layout.dots.isEmpty())
        assertEquals(0, layout.columns)
        assertEquals(listOf(0), layout.starts)
    }

    @Test
    fun `an amount is split into its number, its decimals and its symbol`() {
        assertEquals(listOf("12 345" to 0, ".60" to 6, "₴" to 10), parts("12 345.60 ₴"))
        assertEquals(listOf("5" to 0, "zł" to 2), parts("5 zł"))
        assertNotNull(figureParts("5 zł", null)!!.last().dots)
        assertNull(figureParts("5 CHF", null)!!.last().dots)
        assertEquals(listOf("1234." to 0, "$" to 6), parts("1234. $"))
        assertEquals(listOf("−7" to 0, "₽" to 3), parts("−7", symbol = "₽"))
        assertEquals(listOf("+" to 0), parts("+"))
    }

    @Test
    fun `a number the dots cannot spell has no parts`() {
        assertNull(figureParts("1’234.50 ₴", null))
        assertNull(figureParts("—", null))
    }

    private fun parts(text: String, symbol: String? = null) = figureParts(text, symbol)!!.map { it.text to it.offset }
}
