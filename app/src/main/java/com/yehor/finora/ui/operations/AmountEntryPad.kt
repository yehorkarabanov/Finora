package com.yehor.finora.ui.operations

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.unit.IntSize
import com.yehor.finora.R
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraSpacing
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
    keyHeight: Dp = Dimens.Editor.DefaultKeyHeight,
    /** True while the shown amount is only a suggestion: the first digit replaces it instead of going after it. */
    fresh: Boolean = false,
    /** Takes the place of the quick-amount row (the fractions of a share); it brings its own [CalculatorToggle]. */
    quickRow: (@Composable () -> Unit)? = null,
) {
    val symbols = remember { DecimalFormatSymbols.getInstance() }
    val reduceMotion = rememberReduceMotion()
    BackHandler(enabled = calculator.active) { calculator.close()?.let(onAmountChange) }
    // The calculator toggle keeps its place in the row; while the calculator is open the amount pills step aside
    // (AC replaces the clear pill).
    if (quickRow != null) {
        quickRow()
    } else if (showQuickAmounts) {
        QuickAmountRow(
            amountText = amountText,
            currencySymbol = currencySymbol,
            onAmountChange = onAmountChange,
            showAmountPills = !calculator.active,
            trailing = { CalculatorToggle(calculator, amountText, onAmountChange) },
        )
    }
    // The calculator pad has a fifth row: the pad fades between layouts while its height grows or shrinks smoothly
    // (anchored at the bottom, clipped so the new top row is revealed, not drawn over the row above), and the amount
    // block above, which takes the remaining height, follows it.
    AnimatedContent(
        targetState = calculator.active,
        contentAlignment = Alignment.BottomCenter,
        transitionSpec = {
            val fade: FiniteAnimationSpec<Float> = if (reduceMotion) snap() else FinoraMotion.fade()
            val size: FiniteAnimationSpec<IntSize> = if (reduceMotion) snap() else FinoraMotion.fade()
            fadeIn(fade) togetherWith fadeOut(fade) using SizeTransform(clip = true) { _, _ -> size }
        },
        label = "amountPad",
    ) { calculatorPad ->
        NumberPad(
            decimalLabel = symbols.decimalSeparator.toString(),
            decimalEnabled = scale > 0,
            onKey = { key ->
                if (calculatorPad) {
                    calculator.key(key, scale)?.let(onAmountChange)
                } else {
                    val replaces = fresh && !caret.shown && key != AmountKeypad.BACKSPACE
                    onAmountChange(caret.applyKey(if (replaces) "" else amountText, key, scale))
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
 * The account pill of an amount block. On short screens, where [AmountEntryPad] shows no quick row
 * ([quickRowHidden]), the [CalculatorToggle] sits beside it. Both are 48dp tall, so the row adds no height.
 */
@Composable
internal fun AccountPillRow(
    quickRowHidden: Boolean,
    calculator: AmountCalculatorState,
    amountText: String,
    onAmountChange: (String) -> Unit,
    accountPill: @Composable (Modifier) -> Unit,
) {
    if (!quickRowHidden) {
        accountPill(Modifier)
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
        accountPill(Modifier.weight(1f, fill = false))
        CalculatorToggle(calculator, amountText, onAmountChange)
    }
}

/** The calculator's error message ("can't divide by zero", "check the expression"), or null. */
@Composable
internal fun calculatorErrorText(calculator: AmountCalculatorState): String? = when (calculator.error) {
    AmountExpression.Evaluation.DivisionByZero -> stringResource(R.string.calculator_error_divide_by_zero)
    AmountExpression.Evaluation.Invalid -> stringResource(R.string.calculator_error_invalid)
    else -> null
}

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
                Modifier.padding(horizontal = FinoraSpacing.lg, vertical = FinoraSpacing.md),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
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
internal fun CalculatorPadLightPreview() = CalculatorPreview(false)

@Preview(name = "Calculator pad · dark", showBackground = true, widthDp = 380)
@Composable
private fun CalculatorPadDarkPreview() = CalculatorPreview(true)
