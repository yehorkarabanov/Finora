package com.yehor.finora.ui.operations

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * The keypad's calculator mode for one amount: whether it is open, the expression typed so far, the caret in it and
 * the amount it was opened from. The amount is written live while typing; an error (division by zero, a malformed
 * expression) leaves it untouched and, if the mode is closed in that state, puts the amount back to what it was.
 * The caret follows typing at the end until the user places it by tapping the expression ([caretShown]).
 */
@Stable
internal class AmountCalculatorState private constructor(
    active: Boolean,
    expression: String,
    before: String,
    caret: Int,
    caretShown: Boolean,
) {
    var active by mutableStateOf(active)
        private set
    var expression by mutableStateOf(expression)
        private set
    private var before by mutableStateOf(before)

    /** A raw index into [expression] where keys go in. */
    var caret by mutableIntStateOf(caret)
        private set

    /** True once the user has placed the caret by tapping the expression; only then is it drawn. */
    var caretShown by mutableStateOf(caretShown)
        private set

    /** The error the expression is in, or null: [Evaluation.DivisionByZero] or [Evaluation.Invalid]. */
    val error: AmountExpression.Evaluation?
        get() = if (!active) null else AmountExpression.evaluate(expression).takeIf {
            it is AmountExpression.Evaluation.DivisionByZero || it is AmountExpression.Evaluation.Invalid
        }

    val hasError: Boolean get() = error != null

    /** Opens the mode seeded with [amountText], which it remembers as the amount to go back to. */
    fun open(amountText: String) {
        before = amountText
        expression = AmountExpression.seed(amountText)
        caret = expression.length
        caretShown = false
        active = true
    }

    /** Applies [key] (EQUALS closes). Returns the amount text to write, or null when the amount must not change. */
    fun key(key: String, scale: Int): String? {
        if (key == AmountExpression.EQUALS) {
            if (hasError) return null
            val result = amountOf(expression, scale)
            active = false
            return result
        }
        val edit = AmountExpression.applyKey(expression, caret, key)
        expression = edit.text
        caret = edit.caret
        return amountOf(expression, scale)
    }

    /** Closes the mode. Returns the amount from before when it ends in an error, else null (the amount is already live). */
    fun close(): String? {
        val restore = if (hasError) before else null
        active = false
        return restore
    }

    /** Empties the expression (clear pill, long-press backspace); returns the empty amount. */
    fun clear(): String {
        expression = ""
        caret = 0
        return ""
    }

    /** Puts the caret at raw index [raw] of the expression (a tap on it) and shows it. */
    fun place(raw: Int) {
        caret = raw.coerceIn(0, expression.length)
        caretShown = true
    }

    private fun amountOf(expression: String, scale: Int): String? = when (val result = AmountExpression.evaluate(expression)) {
        AmountExpression.Evaluation.Empty -> ""
        is AmountExpression.Evaluation.Value -> AmountExpression.toAmountText(result.value, scale)
        AmountExpression.Evaluation.DivisionByZero, AmountExpression.Evaluation.Invalid -> null
    }

    companion object {
        fun initial() = AmountCalculatorState(false, "", "", 0, false)

        val Saver: Saver<AmountCalculatorState, Any> = listSaver(
            save = { listOf(it.active, it.expression, it.before, it.caret, it.caretShown) },
            restore = { AmountCalculatorState(it[0] as Boolean, it[1] as String, it[2] as String, it[3] as Int, it[4] as Boolean) },
        )
    }
}

/** A saved [AmountCalculatorState]; a change of [inputs] (e.g. the transfer side being edited) starts a fresh one. */
@Composable
internal fun rememberAmountCalculator(vararg inputs: Any?): AmountCalculatorState =
    rememberSaveable(*inputs, saver = AmountCalculatorState.Saver) { AmountCalculatorState.initial() }
