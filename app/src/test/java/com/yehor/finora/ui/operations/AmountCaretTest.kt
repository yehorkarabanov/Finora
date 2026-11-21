package com.yehor.finora.ui.operations

import androidx.compose.runtime.saveable.SaverScope
import com.yehor.finora.ui.operations.AmountKeypad.BACKSPACE
import com.yehor.finora.ui.operations.AmountKeypad.DECIMAL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AmountCaretTest {

    private val scope = object : SaverScope {
        override fun canBeSaved(value: Any): Boolean = true
    }

    private fun roundTrip(caret: AmountCaret): AmountCaret {
        val saved = with(AmountCaret.Saver) { scope.save(caret) }!!
        return AmountCaret.Saver.restore(saved)!!
    }

    @Test
    fun `a fresh caret sits at the end and is hidden`() {
        val caret = AmountCaret.initial()
        assertEquals(0, caret.indexIn(""))
        assertEquals(3, caret.indexIn("123"))
        assertFalse(caret.shown)
    }

    @Test
    fun `place puts the caret in its text, clamped, and shows it`() {
        val caret = AmountCaret.initial()
        caret.place("1234", 2)
        assertEquals(2, caret.indexIn("1234"))
        assertTrue(caret.shown)
        caret.place("1234", 99)
        assertEquals(4, caret.indexIn("1234"))
        caret.place("1234", -3)
        assertEquals(0, caret.indexIn("1234"))
    }

    @Test
    fun `another text puts the caret at its end`() {
        val caret = AmountCaret.initial()
        caret.place("1234", 1)
        assertEquals(5, caret.indexIn("12345"))
    }

    @Test
    fun `applyKey edits at the caret and moves it`() {
        val caret = AmountCaret.initial()
        caret.place("134", 1)
        val text = caret.applyKey("134", "2", scale = 2)
        assertEquals("1234", text)
        assertEquals(2, caret.indexIn(text))
        val deleted = caret.applyKey(text, BACKSPACE, scale = 2)
        assertEquals("134", deleted)
        assertEquals(1, caret.indexIn(deleted))
        val withDot = caret.applyKey(deleted, DECIMAL, scale = 2)
        assertEquals("1.34", withDot)
        assertEquals(2, caret.indexIn(withDot))
    }

    @Test
    fun `applyKey without a placed caret types at the end`() {
        val caret = AmountCaret.initial()
        assertEquals("125", caret.applyKey("12", "5", scale = 2))
        assertEquals(3, caret.indexIn("125"))
        assertFalse(caret.shown)
    }

    @Test
    fun `an ignored key keeps the caret`() {
        val caret = AmountCaret.initial()
        caret.place("1.25", 2)
        assertEquals("1.25", caret.applyKey("1.25", "7", scale = 2))
        assertEquals(2, caret.indexIn("1.25"))
    }

    @Test
    fun `an outside change that brings the same text back leaves the caret at the end`() {
        // M1: "10" with the caret after "1", then the clear pill, then "+10".
        val caret = AmountCaret.initial()
        caret.observe("10")
        caret.place("10", 1)
        caret.observe("10")
        assertEquals(1, caret.indexIn("10"))
        caret.observe("")
        caret.observe("10")
        assertEquals(2, caret.indexIn("10"))
        assertEquals("105", caret.applyKey("10", "5", scale = 2))
    }

    @Test
    fun `keypad edits survive being observed`() {
        val caret = AmountCaret.initial()
        caret.place("10", 1)
        val text = caret.applyKey("10", "5", scale = 2)
        caret.observe(text)
        assertEquals(2, caret.indexIn(text))
    }

    @Test
    fun `a frame that still shows the text before a keypad edit is not an outside change`() {
        val caret = AmountCaret.initial()
        caret.place("10", 1)
        val text = caret.applyKey("10", "5", scale = 2)
        caret.observe("10")
        caret.observe(text)
        assertEquals(2, caret.indexIn(text))
    }

    @Test
    fun `an outside change right after a keypad edit resets the caret`() {
        val caret = AmountCaret.initial()
        caret.place("10", 1)
        val text = caret.applyKey("10", "5", scale = 2)
        caret.observe(text)
        // The previous text coming back later is an outside change (e.g. clear, then a pill).
        caret.observe("10")
        assertEquals(2, caret.indexIn("10"))
        caret.observe(text)
        assertEquals(3, caret.indexIn(text))
    }

    @Test
    fun `a text change the keypad did not make resets the caret`() {
        // Currency change or prefill: the text changes while the keypad is idle.
        val caret = AmountCaret.initial()
        caret.place("12.50", 2)
        caret.observe("12.5")
        assertEquals(4, caret.indexIn("12.5"))
        caret.observe("12.50")
        assertEquals(5, caret.indexIn("12.50"))
    }

    @Test
    fun `the saver keeps the caret, its text and visibility`() {
        val caret = AmountCaret.initial()
        caret.place("1234", 2)
        val restored = roundTrip(caret)
        assertEquals(2, restored.indexIn("1234"))
        assertEquals(5, restored.indexIn("12345"))
        assertTrue(restored.shown)
    }

    @Test
    fun `the saver keeps a fresh caret fresh`() {
        val restored = roundTrip(AmountCaret.initial())
        assertFalse(restored.shown)
        // No text is attached, so even an empty amount puts the caret at its end.
        assertEquals(0, restored.indexIn(""))
        assertEquals(2, restored.indexIn("12"))
    }

    @Test
    fun `the saver keeps a caret placed in an empty amount`() {
        val caret = AmountCaret.initial()
        caret.place("", 0)
        val restored = roundTrip(caret)
        assertTrue(restored.shown)
        assertEquals(0, restored.indexIn(""))
        assertEquals(1, restored.indexIn("5"))
    }
}
