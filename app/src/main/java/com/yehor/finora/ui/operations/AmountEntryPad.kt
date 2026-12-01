package com.yehor.finora.ui.operations

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.PreviewTheme
import java.text.DecimalFormatSymbols

/**
 * The amount keypad every editor shares: the quick-amount row (with the calculator toggle) over the [NumberPad],
 * which switches to the calculator pad while [calculator] is open. Digits edit the amount at the [caret]; in
 * calculator mode every key goes through [calculator] and the live result is written to the amount. Back closes
 * the calculator first. [showQuickAmounts] only governs the +10/+25/+50 pills: the row stays for the toggle.
 */
@Composable
internal fun AmountEntryPad(
    amountText: String,
    scale: Int,
    currencySymbol: String,
    caret: AmountCaret,
    calculator: AmountCalculatorState,
    onAmountChange: (String) -> Unit,
    showQuickAmounts: Boolean,
    keyHeight: Dp = DefaultKeyHeight,
) {
    val symbols = remember { DecimalFormatSymbols.getInstance() }
    val haptics = LocalHapticFeedback.current
    val reduceMotion = rememberReduceMotion()
    val closeCalculator: () -> Unit = { calculator.close()?.let(onAmountChange) }
    BackHandler(enabled = calculator.active, onBack = closeCalculator)
    QuickAmountRow(
        amountText = amountText,
        currencySymbol = currencySymbol,
        onAmountChange = onAmountChange,
        showIncrements = showQuickAmounts && !calculator.active,
        clearVisible = if (calculator.active) calculator.expression.isNotEmpty() else amountText.isNotEmpty(),
        onClear = { onAmountChange(if (calculator.active) calculator.clear() else "") },
        calculatorActive = calculator.active,
        onCalculatorToggle = {
            haptics.performHapticFeedback(HapticFeedbackType.KeyboardTap)
            if (calculator.active) closeCalculator() else calculator.open(amountText)
        },
    )
    val fade: FiniteAnimationSpec<Float> = if (reduceMotion) snap() else FinoraMotion.fade()
    Crossfade(targetState = calculator.active, animationSpec = fade, label = "amountPad") { calculatorPad ->
        NumberPad(
            decimalLabel = symbols.decimalSeparator.toString(),
            decimalEnabled = scale > 0,
            onKey = { key ->
                if (calculatorPad) {
                    calculator.key(key, scale)?.let(onAmountChange)
                } else {
                    onAmountChange(caret.applyKey(amountText, key, scale))
                }
            },
            onClear = { onAmountChange(if (calculatorPad) calculator.clear() else "") },
            keyHeight = keyHeight,
            calculator = calculatorPad,
            equalsEnabled = !calculator.hasError,
        )
    }
}

/** The calculator's expression as shown above the amount, or null while the calculator is closed. */
@Composable
internal fun calculatorExpressionText(calculator: AmountCalculatorState, symbols: DecimalFormatSymbols): String? =
    if (calculator.active) AmountExpression.format(calculator.expression, symbols.groupingSeparator, symbols.decimalSeparator) else null

/** The "can't divide by zero" message while the calculator is in that state, otherwise null. */
@Composable
internal fun calculatorErrorText(calculator: AmountCalculatorState): String? =
    if (calculator.hasError) stringResource(R.string.calculator_error_divide_by_zero) else null

@Composable
private fun CalculatorPreview(dark: Boolean) {
    PreviewTheme(dark) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            val calculator = remember {
                AmountCalculatorState.initial().also { state ->
                    state.open("")
                    "100%(10+10)".forEach { state.key(it.toString(), 2) }
                }
            }
            Column(
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AmountEntryPad(
                    amountText = "20",
                    scale = 2,
                    currencySymbol = "$",
                    caret = remember { AmountCaret.initial() },
                    calculator = calculator,
                    onAmountChange = {},
                    showQuickAmounts = true,
                )
            }
        }
    }
}

@Preview(name = "Calculator pad · light", showBackground = true, widthDp = 380)
@Composable
private fun CalculatorPadLightPreview() = CalculatorPreview(false)

@Preview(name = "Calculator pad · dark", showBackground = true, widthDp = 380)
@Composable
private fun CalculatorPadDarkPreview() = CalculatorPreview(true)
