package com.yehor.finora.designsystem.component.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MinusFlipsSignTest {

    /** [typed] has the minus that was just typed, "|" is the cursor after it. */
    private fun flip(typed: String): String? =
        flippedSign(typed.replace("|", ""), typed.indexOf('|'))?.let { (text, cursor) -> text.take(cursor) + "|" + text.drop(cursor) }

    @Test
    fun `a minus anywhere makes the amount negative and the cursor stays at its digit`() {
        assertEquals("-250.00|", flip("250.00-|"))
        assertEquals("-25|0.00", flip("25-|0.00"))
    }

    @Test
    fun `a second minus makes it positive again`() {
        assertEquals("250|", flip("-250-|"))
        assertEquals("|250", flip("--|250"))
        assertEquals("2|50", flip("-2-|50"))
    }

    @Test
    fun `the minus of any keyboard counts`() {
        for (minus in "−–") {
            assertEquals("-5|", flip("5$minus|"))
            assertEquals("-|5", flip("$minus|5"))
        }
    }

    @Test
    fun `a pasted or typed amount with its minus is left alone`() {
        assertNull(flip("-50|"))
        assertNull(flip("-|"))
        assertNull(flip("50|"))
        assertNull(flip("|"))
    }
}
