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

    // --- Editing at a caret ---------------------------------------------------------------------------------------

    private fun at(expression: String, caret: Int, key: String) = AmountExpression.applyKey(expression, caret, key)

    @Test
    fun `digit inserts at caret and moves it`() {
        assertEquals(AmountExpression.Edit("12+3", 2), at("1+3", 1, "2"))
    }

    @Test
    fun `operator inserts at caret between numbers`() {
        assertEquals(AmountExpression.Edit("1+23", 2), at("123", 1, "+"))
    }

    @Test
    fun `operator next to an operator replaces it`() {
        assertEquals(AmountExpression.Edit("1*3", 2), at("1+3", 2, "*"))
        assertEquals(AmountExpression.Edit("1*3", 2), at("1+3", 1, "*"))
    }

    @Test
    fun `operator at start is ignored`() {
        assertEquals(AmountExpression.Edit("12", 0), at("12", 0, "+"))
    }

    @Test
    fun `backspace deletes before caret`() {
        assertEquals(AmountExpression.Edit("1+3", 1), at("12+3", 2, "⌫"))
        assertEquals(AmountExpression.Edit("12", 0), at("12", 0, "⌫"))
    }

    @Test
    fun `operand limits apply to the number around the caret`() {
        assertEquals(AmountExpression.Edit("1.2345+1", 6), at("1.2345+1", 6, "6"))
        assertEquals(AmountExpression.Edit("5+1", 0), at("5+1", 0, "0"))
        assertEquals(AmountExpression.Edit("1.5+2", 3), at("1.5+2", 3, "."))
    }

    @Test
    fun `decimal in front of a number starts with zero`() {
        assertEquals(AmountExpression.Edit("1+0.5", 4), at("1+5", 2, "."))
    }

    @Test
    fun `open paren before a number`() {
        assertEquals(AmountExpression.Edit("2·(3", 3), at("23", 1, "("))
    }

    @Test
    fun `close paren before a number inserts multiply`() {
        assertEquals(AmountExpression.Edit("(2)·3", 4), at("(23", 2, ")"))
    }

    @Test
    fun `trailing separator is dropped before an operator`() {
        assertEquals("5+", type(listOf("5", ".", "+")))
    }

    @Test
    fun `malformed expression is invalid, not a wrong number`() {
        assertEquals(AmountExpression.Evaluation.Invalid, AmountExpression.evaluate("+3"))
        assertEquals(AmountExpression.Evaluation.Invalid, AmountExpression.evaluate("2+*4"))
        assertEquals(AmountExpression.Evaluation.Invalid, AmountExpression.evaluate("2)+3"))
        assertEquals(AmountExpression.Evaluation.Invalid, AmountExpression.evaluate("(+2)"))
    }

    @Test
    fun `raw and display offsets map through grouping and operator spacing`() {
        // "1000+2" → "1,000 + 2" (thin spaces around +)
        assertEquals(0, AmountExpression.rawToDisplay("1000+2", 0, ','))
        assertEquals(3, AmountExpression.rawToDisplay("1000+2", 2, ','))
        assertEquals(5, AmountExpression.rawToDisplay("1000+2", 4, ','))
        assertEquals(8, AmountExpression.rawToDisplay("1000+2", 5, ','))
        assertEquals(9, AmountExpression.rawToDisplay("1000+2", 6, ','))
        assertEquals(4, AmountExpression.displayToRaw("1000+2", 6, ','))
        assertEquals(5, AmountExpression.displayToRaw("1000+2", 8, ','))
        assertEquals(6, AmountExpression.displayToRaw("1000+2", 20, ','))
    }

    @Test
    fun `parens key opens when nothing is open`() {
        assertEquals("(", type(listOf("()")))
        assertEquals("2+(", type(listOf("2", "+", "()")))
    }

    @Test
    fun `parens key opens with multiply after a value when nothing is open`() {
        assertEquals("2·(", type(listOf("2", "()")))
    }

    @Test
    fun `parens key closes after a value when one is open`() {
        assertEquals("(2+3)", type(listOf("()", "2", "+", "3", "()")))
    }

    @Test
    fun `parens key nests after an operator inside an open paren`() {
        assertEquals("(2+(", type(listOf("()", "2", "+", "()")))
    }

    @Test
    fun `parens key decides from the text before the caret`() {
        assertEquals(AmountExpression.Edit("(2)·3", 4), AmountExpression.applyKey("(23", 2, "()"))
    }

    @Test
    fun `pad keys are the 4x5 layout`() {
        assertEquals(
            listOf("AC", "()", "%", "/", "7", "8", "9", "*", "4", "5", "6", "-", "1", "2", "3", "+", "0", ".", "⌫", "="),
            AmountExpression.PAD_KEYS,
        )
    }
}
