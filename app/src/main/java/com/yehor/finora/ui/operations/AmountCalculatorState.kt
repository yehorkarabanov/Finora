package com.yehor.finora.ui.operations

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * The keypad's calculator mode for one amount: whether it is open, the expression typed so far and the amount it
 * was opened from. The amount is written live while typing; a division by zero leaves it untouched and, if the
 * mode is closed in that state, puts the amount back to what it was before.
 */
@Stable
internal class AmountCalculatorState private constructor(active: Boolean, expression: String, before: String) {
    var active by mutableStateOf(active)
        private set
    var expression by mutableStateOf(expression)
        private set
    private var before by mutableStateOf(before)

    val hasError: Boolean
        get() = active && AmountExpression.evaluate(expression) is AmountExpression.Evaluation.DivisionByZero

    /** Opens the mode seeded with [amountText], which it remembers as the amount to go back to. */
    fun open(amountText: String) {
        before = amountText
        expression = AmountExpression.seed(amountText)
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
        expression = AmountExpression.applyKey(expression, key)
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
        return ""
    }

    private fun amountOf(expression: String, scale: Int): String? = when (val result = AmountExpression.evaluate(expression)) {
        AmountExpression.Evaluation.Empty -> ""
        is AmountExpression.Evaluation.Value -> AmountExpression.toAmountText(result.value, scale)
        AmountExpression.Evaluation.DivisionByZero -> null
    }

    companion object {
        fun initial() = AmountCalculatorState(false, "", "")

        val Saver: Saver<AmountCalculatorState, Any> = listSaver(
            save = { listOf(it.active, it.expression, it.before) },
            restore = { AmountCalculatorState(it[0] as Boolean, it[1] as String, it[2] as String) },
        )
    }
}

/** A saved [AmountCalculatorState]; a change of [inputs] (e.g. the transfer side being edited) starts a fresh one. */
@Composable
internal fun rememberAmountCalculator(vararg inputs: Any?): AmountCalculatorState =
    rememberSaveable(*inputs, saver = AmountCalculatorState.Saver) { AmountCalculatorState.initial() }
