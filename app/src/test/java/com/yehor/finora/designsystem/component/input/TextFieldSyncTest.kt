package com.yehor.finora.designsystem.component.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextFieldSyncTest {

    @Test
    fun `late echoes never overwrite newer typing`() {
        val s = TextSync("")
        assertTrue(s.onTyped("a"))
        assertTrue(s.onTyped("ab"))
        assertNull(s.onValue("a", current = "ab"))
        assertNull(s.onValue("ab", current = "ab"))
    }

    @Test
    fun `skipped echoes are fine`() {
        val s = TextSync("")
        s.onTyped("a")
        s.onTyped("ab")
        s.onTyped("abc")
        assertNull(s.onValue("abc", current = "abc"))
        // Nothing is waiting any more, so this is a real change from outside.
        assertEquals("ab", s.onValue("ab", current = "abc"))
    }

    @Test
    fun `outside reset wins`() {
        val s = TextSync("tea")
        s.onTyped("teas")
        assertEquals("", s.onValue("", current = "teas"))
    }

    @Test
    fun `text set from outside is not reported back`() {
        val s = TextSync("tea")
        s.onValue("", current = "tea")
        assertFalse(s.onTyped(""))
    }
}
