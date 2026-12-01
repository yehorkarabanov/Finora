package com.yehor.finora.ui.operations

import com.yehor.finora.ui.operations.AmountExpression.Evaluation.DivisionByZero
import com.yehor.finora.ui.operations.AmountExpression.Evaluation.Empty
import com.yehor.finora.ui.operations.AmountExpression.Evaluation.Value
import org.junit.Assert.assertEquals
import org.junit.Test

class AmountExpressionTest {

    private fun type(keys: List<String>): String = keys.fold("") { acc, k -> AmountExpression.applyKey(acc, k) }

    private fun eval(expression: String, scale: Int = 2): String =
        AmountExpression.toAmountText((AmountExpression.evaluate(expression) as Value).value, scale)

    @Test
    fun `percent of`() {
        assertEquals("20", eval("100%20"))
    }

    @Test
    fun `percent with bracketed sides`() {
        assertEquals("20", eval("(80+20)%20"))
        assertEquals("20", eval("100%(10+10)"))
    }

    @Test
    fun `percent binds like multiply`() {
        assertEquals("220", eval("200+100%20"))
    }

    @Test
    fun `precedence and parens`() {
        assertEquals("330", eval("(120+45)*2"))
        assertEquals("7", eval("1+2*3"))
        assertEquals("2", eval("8/2/2"))
        assertEquals("4", eval("10-4-2"))
    }

    @Test
    fun `division rounds half up to scale`() {
        assertEquals("33.33", eval("100/3"))
        assertEquals("0.67", eval("2/3"))
    }

    @Test
    fun `zero scale rounds to whole`() {
        assertEquals("83", eval("1000%8.3", scale = 0))
    }

    @Test
    fun `division by zero`() {
        assertEquals(DivisionByZero, AmountExpression.evaluate("10/0"))
        assertEquals(DivisionByZero, AmountExpression.evaluate("10/(5-5)"))
    }

    @Test
    fun `incomplete expression evaluates its valid prefix`() {
        assertEquals("5", eval("5-"))
        assertEquals("5", eval("(2+3"))
        assertEquals("2", eval("2*("))
        assertEquals("12", eval("12."))
    }

    @Test
    fun `empty`() {
        assertEquals(Empty, AmountExpression.evaluate(""))
        assertEquals(Empty, AmountExpression.evaluate("("))
    }

    @Test
    fun `non-positive result writes zero`() {
        assertEquals("0", eval("5-10"))
        assertEquals("0", eval("5-5"))
    }

    @Test
    fun `operator replaces operator`() {
        assertEquals("5*", type(listOf("5", "+", "*")))
    }

    @Test
    fun `operator ignored at start and after open paren`() {
        assertEquals("", type(listOf("+")))
        assertEquals("(", type(listOf("(", "*")))
    }

    @Test
    fun `open paren after number inserts multiply`() {
        assertEquals("2·(3", type(listOf("2", "(", "3")))
        assertEquals("6", eval("2·(3"))
    }

    @Test
    fun `digit after close paren inserts multiply`() {
        assertEquals("(2)·3", type(listOf("(", "2", ")", "3")))
    }

    @Test
    fun `close paren only when balanced and after a value`() {
        assertEquals("2", type(listOf("2", ")")))
        assertEquals("(2+", type(listOf("(", "2", "+", ")")))
    }

    @Test
    fun `operand limits`() {
        assertEquals("1.2345", type("1.23456".map { it.toString() }))
        assertEquals("5", type(listOf("0", "5")))
        assertEquals("0.5", type(listOf(".", "5")))
        assertEquals("1.5", type(listOf("1", ".", ".", "5")))
        assertEquals("999999999999", type(List(13) { "9" }))
        assertEquals("2+0.5", type(listOf("2", "+", ".", "5")))
    }

    @Test
    fun `backspace removes last character`() {
        assertEquals("12+", type(listOf("1", "2", "+", "3", "⌫")))
        assertEquals("", type(listOf("⌫")))
    }

    @Test
    fun `backspace removes auto multiply with its trigger`() {
        assertEquals("2", type(listOf("2", "(", "⌫")))
    }

    @Test
    fun `seed from amount`() {
        assertEquals("12", AmountExpression.seed("12."))
        assertEquals("", AmountExpression.seed(""))
        assertEquals("12.5", AmountExpression.seed("12.5"))
    }

    @Test
    fun `format uses glyphs, grouping and thin spaces`() {
        assertEquals("1,000 × (2 − 1.5)", AmountExpression.format("1000*(2-1.5)", ',', '.'))
        assertEquals("2 × (3", AmountExpression.format("2·(3", ',', '.'))
        assertEquals("100 % 20", AmountExpression.format("100%20", ' ', ','))
        assertEquals("1 234,5", AmountExpression.format("1234.5", ' ', ','))
    }

    @Test
    fun `pad keys are the 4x5 layout`() {
        assertEquals(
            listOf("1", "2", "3", "/", "(", "4", "5", "6", "*", ")", "7", "8", "9", "-", "%", ".", "0", "⌫", "+", "="),
            AmountExpression.PAD_KEYS,
        )
    }
}
