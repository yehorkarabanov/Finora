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

    /** Fraction digits accepted in one operand; the result is rounded to the currency scale anyway. */
    const val MAX_FRACTION_DIGITS = 4

    internal const val AUTO_TIMES = '·'
    private const val OPERATORS = "+-*/%"
    private const val THIN_SPACE = ' '

    /** The calculator pad, row-major, 4 rows of 5 keys. */
    val PAD_KEYS: List<String> = listOf(
        "1", "2", "3", DIVIDE, OPEN,
        "4", "5", "6", TIMES, CLOSE,
        "7", "8", "9", MINUS, PERCENT,
        AmountKeypad.DECIMAL, "0", AmountKeypad.BACKSPACE, PLUS, EQUALS,
    )

    sealed interface Evaluation {
        data object Empty : Evaluation
        data class Value(val value: BigDecimal) : Evaluation
        data object DivisionByZero : Evaluation
    }

    /** The expression after one key press; a key that would make it invalid is ignored. */
    fun applyKey(expression: String, key: String): String {
        val last = expression.lastOrNull()
        return when {
            key == AmountKeypad.BACKSPACE -> expression.dropLast(1).removeSuffix(AUTO_TIMES.toString())
            key.length == 1 && key[0].isDigit() -> digit(expression, key[0])
            key == AmountKeypad.DECIMAL -> decimal(expression)
            key.length == 1 && key[0] in OPERATORS -> when {
                last == null || last == '(' -> expression
                last in OPERATORS -> expression.dropLast(1) + key
                else -> expression + key
            }
            key == OPEN -> if (last != null && (last.isDigit() || last == '.' || last == ')')) "$expression$AUTO_TIMES(" else "$expression("
            key == CLOSE -> {
                val open = expression.count { it == '(' } - expression.count { it == ')' }
                if (open > 0 && last != null && (last.isDigit() || last == '.' || last == ')')) "$expression)" else expression
            }
            else -> expression
        }
    }

    private fun currentNumber(expression: String): String = expression.takeLastWhile { it.isDigit() || it == '.' }

    private fun digit(expression: String, key: Char): String {
        if (expression.lastOrNull() == ')') return "$expression$AUTO_TIMES$key"
        val number = currentNumber(expression)
        // A lone leading "0" is replaced by the digit typed right after it.
        if (number == "0") return expression.dropLast(1) + key
        val dot = number.indexOf('.')
        if (dot >= 0 && number.length - dot - 1 >= MAX_FRACTION_DIGITS) return expression
        if (dot < 0 && number.length >= AmountKeypad.MAX_INTEGER_DIGITS) return expression
        return expression + key
    }

    private fun decimal(expression: String): String {
        if (expression.lastOrNull() == ')') return "$expression${AUTO_TIMES}0."
        val number = currentNumber(expression)
        return when {
            '.' in number -> expression
            number.isEmpty() -> "${expression}0."
            else -> "$expression."
        }
    }

    /**
     * Evaluates [expression]. While it is incomplete, trailing operators and open parentheses are dropped and the
     * unclosed ones are closed, so the result is that of its longest valid prefix.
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
    fun format(expression: String, groupingSeparator: Char, decimalSeparator: Char): String = buildString {
        var i = 0
        while (i < expression.length) {
            val c = expression[i]
            if (c.isDigit() || c == '.') {
                val end = (i until expression.length).firstOrNull { !expression[it].isDigit() && expression[it] != '.' } ?: expression.length
                append(AmountKeypad.format(expression.substring(i, end), groupingSeparator, decimalSeparator))
                i = end
                continue
            }
            when (c) {
                '*', AUTO_TIMES -> append("$THIN_SPACE×$THIN_SPACE")
                '/' -> append("$THIN_SPACE÷$THIN_SPACE")
                '-' -> append("$THIN_SPACE−$THIN_SPACE")
                '+', '%' -> append("$THIN_SPACE$c$THIN_SPACE")
                else -> append(c)
            }
            i++
        }
    }

    /** Recursive descent over a complete expression: `expr := term (+|- term)*`, `term := factor (*|/|%|· factor)*`. */
    private class Parser(private val s: String) {
        private var pos = 0

        fun parse(): BigDecimal = expression()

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
            if (s[pos] == '(') {
                pos++
                val value = expression()
                pos++ // ')'
                return value
            }
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
            return BigDecimal(s.substring(start, pos).removeSuffix("."))
        }
    }
}
