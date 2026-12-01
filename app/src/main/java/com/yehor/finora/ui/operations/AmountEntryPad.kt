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
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.yehor.finora.designsystem.component.input.SmallPill
import com.yehor.finora.designsystem.icon.AppIcons

/**
 * The amount keypad every editor shares: the quick-amount row (with the calculator toggle) over the [NumberPad],
 * which switches to the calculator pad while [calculator] is open. Digits edit the amount at the [caret]; in
 * calculator mode every key goes through [calculator] and the live result is written to the amount. Back closes
 * the calculator first. When [showQuickAmounts] is false (short screens) the whole row is left out so Next keeps
 * its room, and the amount block shows the [CalculatorToggle] beside the account pill instead ([AccountPillRow]).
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
    val reduceMotion = rememberReduceMotion()
    BackHandler(enabled = calculator.active) { calculator.close()?.let(onAmountChange) }
    if (showQuickAmounts) {
        QuickAmountRow(
            amountText = amountText,
            currencySymbol = currencySymbol,
            onAmountChange = onAmountChange,
            showIncrements = !calculator.active,
            clearVisible = if (calculator.active) calculator.expression.isNotEmpty() else amountText.isNotEmpty(),
            onClear = { onAmountChange(if (calculator.active) calculator.clear() else "") },
            trailing = { CalculatorToggle(calculator, amountText, onAmountChange) },
        )
    }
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

/** The icon-only pill that opens the calculator (seeded from [amountText]) and closes it again. */
@Composable
internal fun CalculatorToggle(calculator: AmountCalculatorState, amountText: String, onAmountChange: (String) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val description = stringResource(if (calculator.active) R.string.calculator_close else R.string.calculator_open)
    SmallPill(
        label = null,
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.KeyboardTap)
            if (calculator.active) calculator.close()?.let(onAmountChange) else calculator.open(amountText)
        },
        modifier = Modifier.semantics { contentDescription = description },
        icon = AppIcons.Calculator,
    )
}

/**
 * The account pill of a keypad screen's amount block; with [withCalculator] (short screens, where [AmountEntryPad]
 * drops its quick row) the [CalculatorToggle] sits beside it. Both are 48dp tall, so the row adds no height.
 */
@Composable
internal fun AccountPillRow(
    withCalculator: Boolean,
    calculator: AmountCalculatorState,
    amountText: String,
    onAmountChange: (String) -> Unit,
    accountPill: @Composable (Modifier) -> Unit,
) {
    if (!withCalculator) {
        accountPill(Modifier)
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        accountPill(Modifier.weight(1f, fill = false))
        CalculatorToggle(calculator, amountText, onAmountChange)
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
