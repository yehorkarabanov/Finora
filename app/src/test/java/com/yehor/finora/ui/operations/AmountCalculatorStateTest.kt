package com.yehor.finora.ui.operations

import androidx.compose.runtime.saveable.SaverScope
import com.yehor.finora.ui.operations.AmountCalculatorState.Companion.initial
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmountCalculatorStateTest {

    private fun opened(amount: String) = initial().also { it.open(amount) }

    @Test fun `open seeds from amount`() { val s = initial(); s.open("45"); assertTrue(s.active); assertEquals("45", s.expression) }

    @Test fun `keys return live amount`() {
        val s = opened("45")
        assertEquals("45", s.key("+", 2)); assertEquals("48", s.key("3", 2)); assertEquals("75", s.key("0", 2))
    }

    @Test fun `keys go in at the placed caret`() {
        val s = opened("13"); s.place(1)
        assertEquals("123", s.key("2", 2)); assertEquals("123", s.expression); assertEquals(2, s.caret); assertTrue(s.caretShown)
    }

    @Test fun `caret follows typing at the end until placed`() {
        val s = opened("12"); assertEquals(2, s.caret); assertFalse(s.caretShown)
        s.key("+", 2); assertEquals(3, s.caret)
    }

    @Test fun `malformed expression keeps amount and flags error`() {
        val s = opened("2+3"); s.place(1)
        assertNull(s.key("⌫", 2)); assertEquals("+3", s.expression); assertTrue(s.hasError); assertEquals("2+3", s.close())
    }

    @Test fun `AC clears expression and amount`() {
        val s = opened("12"); s.key("+", 2)
        assertEquals("", s.key("AC", 2)); assertEquals("", s.expression); assertEquals(0, s.caret); assertTrue(s.active)
    }

    @Test fun `empty expression writes empty amount`() { val s = opened("5"); assertEquals("", s.key("⌫", 2)) }

    @Test fun `division by zero keeps amount and flags error`() {
        val s = opened("10"); s.key("/", 2); assertNull(s.key("0", 2)); assertTrue(s.hasError)
    }

    @Test fun `equals closes with result`() {
        val s = opened("100"); s.key("%", 2); s.key("2", 2); s.key("0", 2)
        assertEquals("20", s.key("=", 2)); assertFalse(s.active)
    }

    @Test fun `equals while in error stays open`() {
        val s = opened("10"); s.key("/", 2); s.key("0", 2)
        assertNull(s.key("=", 2)); assertTrue(s.active)
    }

    @Test fun `close with error restores before`() {
        val s = opened("10"); s.key("/", 2); s.key("0", 2)
        assertEquals("10", s.close()); assertFalse(s.active)
    }

    @Test fun `close without error keeps live amount`() {
        val s = opened("10"); s.key("+", 2); s.key("5", 2); assertNull(s.close())
    }

    @Test fun `saver round trip`() {
        val s = opened("10"); s.key("/", 2); s.key("0", 2)
        val saved = with(AmountCalculatorState.Saver) { SaverScope { true }.save(s) }!!
        val r = AmountCalculatorState.Saver.restore(saved)!!
        assertTrue(r.active); assertEquals("10/0", r.expression); assertEquals("10", r.close())
    }

    @Test fun `clear empties expression and amount`() {
        val s = opened("12"); assertEquals("", s.clear()); assertEquals("", s.expression); assertTrue(s.active)
    }
}
