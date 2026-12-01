package com.yehor.finora.ui.operations

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Pure rules of the keypad's calculator mode: typing an expression key by key, evaluating it and turning the result
 * into amount text. The expression is stored with ASCII operators (`+ - * / %`), parentheses and `.` as the decimal
 * separator; [AUTO_TIMES] marks a multiply the keypad inserted itself (`2(` → `2·(`), so backspace removes it together
 * with the key that caused it. `%` is binary "percent of": `A % B = A × B / 100`, with the precedence of `×` and `÷`.
 */
object AmountExpression {
    const val PLUS = "+"
    const val MINUS = "-"
    const val TIMES = "*"
    const val DIVIDE = "/"
    const val PERCENT = "%"
    const val OPEN = "("
    const val CLOSE = ")"
    const val EQUALS = "="

    /** The one bracket key: closes an open parenthesis after a value, otherwise opens one. */
    const val PARENS = "()"

    /** Clears the whole expression. */
    const val CLEAR = "AC"

    /** Fraction digits accepted in one operand; the result is rounded to the currency scale anyway. */
    const val MAX_FRACTION_DIGITS = 4

    internal const val AUTO_TIMES = '·'
    private const val OPERATORS = "+-*/%"
    private const val THIN_SPACE = ' '

    /** The calculator pad, row-major, 5 rows of 4 keys (the usual phone-calculator layout). */
    val PAD_KEYS: List<String> = listOf(
        CLEAR, PARENS, PERCENT, DIVIDE,
        "7", "8", "9", TIMES,
        "4", "5", "6", MINUS,
        "1", "2", "3", PLUS,
        "0", AmountKeypad.DECIMAL, AmountKeypad.BACKSPACE, EQUALS,
    )

    /** How many keys a row of [PAD_KEYS] has. */
    const val PAD_COLUMNS = 4

    sealed interface Evaluation {
        data object Empty : Evaluation
        data class Value(val value: BigDecimal) : Evaluation
        data object DivisionByZero : Evaluation

        /** Not a well-formed expression, e.g. after deleting a number between two operators. */
        data object Invalid : Evaluation
    }

    /** The expression after one key press at its end; a key that would make it invalid is ignored. */
    fun applyKey(expression: String, key: String): String = applyKey(expression, expression.length, key).text

    /** The text after a key press and the caret (a raw index into [text]) after it. */
    data class Edit(val text: String, val caret: Int)

    /**
     * Applies one key press at [caret] (a raw index into [expression], clamped): keys insert there, backspace deletes
     * the character before it. A key that would break the operand rules is ignored (text and caret unchanged).
     */
    fun applyKey(expression: String, caret: Int, key: String): Edit {
        val at = caret.coerceIn(0, expression.length)
        val before = expression.substring(0, at)
        val after = expression.substring(at)
        val prev = before.lastOrNull()
        val next = after.firstOrNull()
        val unchanged = Edit(expression, at)
        fun insert(text: String, head: String = before) = Edit(head + text + after, head.length + text.length)
        return when {
            key == CLEAR -> Edit("", 0)
            key == PARENS -> {
                val open = before.count { it == '(' } - before.count { it == ')' }
                applyKey(expression, at, if (open > 0 && prev != null && isValueEnd(prev)) CLOSE else OPEN)
            }
            key == AmountKeypad.BACKSPACE -> {
                if (at == 0) return unchanged
                // An auto-inserted multiply goes together with the key that caused it.
                val head = before.dropLast(1).removeSuffix(AUTO_TIMES.toString())
                Edit(head + after, head.length)
            }
            key.length == 1 && key[0].isDigit() -> digit(before, after, key[0]) ?: unchanged
            key == AmountKeypad.DECIMAL -> decimal(before, after) ?: unchanged
            key.length == 1 && key[0] in OPERATORS -> when {
                prev == null || prev == '(' -> unchanged
                prev in OPERATORS || prev == AUTO_TIMES -> insert(key, before.dropLast(1))
                next != null && (next in OPERATORS || next == AUTO_TIMES) -> Edit(before + key + after.drop(1), at + 1)
                // A dangling separator ("5.") is dropped in front of the operator.
                else -> insert(key, before.removeSuffix("."))
            }
            key == OPEN -> if (prev != null && isValueEnd(prev)) insert("$AUTO_TIMES(") else insert("(")
            key == CLOSE -> {
                val open = before.count { it == '(' } - before.count { it == ')' }
                when {
                    open <= 0 || prev == null || !isValueEnd(prev) -> unchanged
                    next != null && (next.isDigit() || next == '.' || next == '(') -> insert(")$AUTO_TIMES", before.removeSuffix("."))
                    else -> insert(")", before.removeSuffix("."))
                }
            }
            else -> unchanged
        }
    }

    private fun isValueEnd(c: Char) = c.isDigit() || c == '.' || c == ')'

    private fun isNumberChar(c: Char) = c.isDigit() || c == '.'

    private fun digit(before: String, after: String, key: Char): Edit? {
        if (before.lastOrNull() == ')') return Edit("$before$AUTO_TIMES$key$after", before.length + 2)
        val head = before.takeLastWhile(::isNumberChar)
        val tail = after.takeWhile(::isNumberChar)
        // A lone leading "0" is replaced by the digit typed right after it.
        if (head == "0" && '.' !in tail) {
            val text = before.dropLast(1) + key + after
            return Edit(text, before.length).takeIf { isValidNumber("$key$tail") }
        }
        if (!isValidNumber("$head$key$tail")) return null
        return Edit(before + key + after, before.length + 1)
    }

    private fun decimal(before: String, after: String): Edit? {
        if (before.lastOrNull() == ')') return Edit("$before${AUTO_TIMES}0.$after", before.length + 3)
        val head = before.takeLastWhile(::isNumberChar)
        val tail = after.takeWhile(::isNumberChar)
        if ('.' in head || '.' in tail || tail.length > MAX_FRACTION_DIGITS) return null
        val insert = if (head.isEmpty()) "0." else "."
        return Edit(before + insert + after, before.length + insert.length)
    }

    /** One operand: one separator, the integer and fraction digit limits, no leading zero ("05"). */
    private fun isValidNumber(number: String): Boolean {
        val dot = number.indexOf('.')
        val integer = if (dot >= 0) number.substring(0, dot) else number
        if (dot >= 0 && (number.indexOf('.', dot + 1) >= 0 || number.length - dot - 1 > MAX_FRACTION_DIGITS)) return false
        if (integer.length > AmountKeypad.MAX_INTEGER_DIGITS) return false
        return !(integer.length > 1 && integer[0] == '0')
    }

    /**
     * Evaluates [expression]. While it is incomplete at its end, trailing operators and open parentheses are dropped
     * and the unclosed ones are closed, so the result is that of its longest valid prefix. A malformed middle (left
     * by editing at the caret: "+3", "2+*4", a stray ")") is [Evaluation.Invalid], never a silently wrong number.
     */
    fun evaluate(expression: String): Evaluation {
        var source = expression
        while (source.isNotEmpty() && (source.last() in OPERATORS || source.last() == '(' || source.last() == AUTO_TIMES)) {
            source = source.dropLast(1)
        }
        if (source.isEmpty()) return Evaluation.Empty
        source += ")".repeat((source.count { it == '(' } - source.count { it == ')' }).coerceAtLeast(0))
        return try {
            Evaluation.Value(Parser(source).parse())
        } catch (_: ArithmeticException) {
            Evaluation.DivisionByZero
        } catch (_: MalformedExpression) {
            Evaluation.Invalid
        }
    }

    /** [value] as amount text for a currency with [scale] fraction digits; a result that is not positive is "0". */
    fun toAmountText(value: BigDecimal, scale: Int): String {
        val rounded = value.setScale(scale, RoundingMode.HALF_UP)
        return if (rounded.signum() <= 0) "0" else rounded.stripTrailingZeros().toPlainString()
    }

    /** The expression calculator mode starts from: the amount without a dangling separator. */
    fun seed(amountText: String): String = amountText.removeSuffix(".")

    /** [expression] for display: grouped numbers, the locale separator, `× ÷ −` glyphs with thin spaces around operators. */
    fun format(expression: String, groupingSeparator: Char, decimalSeparator: Char): String =
        display(expression, groupingSeparator, decimalSeparator).first

    /** Maps a raw caret index in [expression] to an offset in [format]'s output. */
    fun rawToDisplay(expression: String, caret: Int, groupingSeparator: Char): Int =
        display(expression, groupingSeparator, '.').second[caret.coerceIn(0, expression.length)]

    /** Maps an offset in [format]'s output (a tap) to the raw caret before it. */
    fun displayToRaw(expression: String, offset: Int, groupingSeparator: Char): Int {
        val map = display(expression, groupingSeparator, '.').second
        return (expression.length downTo 0).firstOrNull { map[it] <= offset } ?: 0
    }

    /** The display text and, for every raw caret index 0..length, its display offset. */
    private fun display(expression: String, groupingSeparator: Char, decimalSeparator: Char): Pair<String, IntArray> {
        val map = IntArray(expression.length + 1)
        val out = StringBuilder()
        var i = 0
        while (i < expression.length) {
            val c = expression[i]
            if (isNumberChar(c)) {
                val end = (i until expression.length).firstOrNull { !isNumberChar(expression[it]) } ?: expression.length
                val number = expression.substring(i, end)
                for (k in 0..number.length) map[i + k] = out.length + AmountKeypad.rawToDisplay(number, k)
                out.append(AmountKeypad.format(number, groupingSeparator, decimalSeparator))
                i = end
                continue
            }
            map[i] = out.length
            when (c) {
                '*', AUTO_TIMES -> out.append("$THIN_SPACE×$THIN_SPACE")
                '/' -> out.append("$THIN_SPACE÷$THIN_SPACE")
                '-' -> out.append("$THIN_SPACE−$THIN_SPACE")
                '+', '%' -> out.append("$THIN_SPACE$c$THIN_SPACE")
                else -> out.append(c)
            }
            i++
            map[i] = out.length
        }
        return out.toString() to map
    }

    private class MalformedExpression : Exception()

    /** Recursive descent over a complete expression: `expr := term (+|- term)*`, `term := factor (*|/|%|· factor)*`. */
    private class Parser(private val s: String) {
        private var pos = 0

        fun parse(): BigDecimal = expression().also { if (pos != s.length) throw MalformedExpression() }

        private fun expression(): BigDecimal {
            var value = term()
            while (pos < s.length && (s[pos] == '+' || s[pos] == '-')) {
                val op = s[pos++]
                val right = term()
                value = if (op == '+') value + right else value - right
            }
            return value
        }

        private fun term(): BigDecimal {
            var value = factor()
            while (pos < s.length && (s[pos] == '*' || s[pos] == '/' || s[pos] == '%' || s[pos] == AUTO_TIMES)) {
                val op = s[pos++]
                val right = factor()
                value = when (op) {
                    '/' -> value.divide(right, MathContext.DECIMAL64)
                    '%' -> value.multiply(right).divide(BigDecimal(100))
                    else -> value.multiply(right)
                }
            }
            return value
        }

        private fun factor(): BigDecimal {
            if (pos >= s.length) throw MalformedExpression()
            if (s[pos] == '(') {
                pos++
                val value = expression()
                if (pos >= s.length || s[pos] != ')') throw MalformedExpression()
                pos++
                return value
            }
            val start = pos
            while (pos < s.length && isNumberChar(s[pos])) pos++
            val number = s.substring(start, pos).removeSuffix(".")
            if (number.isEmpty() || number.count { it == '.' } > 1) throw MalformedExpression()
            return BigDecimal(number)
        }
    }
}
