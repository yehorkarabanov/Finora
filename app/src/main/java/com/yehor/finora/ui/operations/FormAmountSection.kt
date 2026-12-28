package com.yehor.finora.ui.operations

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.money.Currency
import java.text.DecimalFormatSymbols

/**
 * The editor's amount block for a form on one page (a schedule, a purchase of an event): the huge amount, a [pill] under
 * it (the account, or who paid), an optional [note], the quick-add pills and the shared keypad.
 */
@Composable
internal fun FormAmountSection(
    amountText: String,
    sign: String,
    currency: Currency,
    note: String?,
    errorText: String?,
    symbols: DecimalFormatSymbols,
    onAmountChange: (String) -> Unit,
    calculator: AmountCalculatorState,
    pill: @Composable () -> Unit,
) {
    val caret = rememberAmountCaret(amountText)
    // At a large text the quick amounts don't fit side by side; the calculator moves up beside the pill then.
    val quickAmounts = !isLargeText()
    Column(
        Modifier.padding(top = FinoraSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
    ) {
        AmountBlock(
            sign = sign,
            amountText = amountText,
            currencySymbol = currency.symbol,
            symbols = symbols,
            error = calculatorErrorText(calculator) ?: errorText,
            maxFontSize = Dimens.Editor.LargeAmountSize,
            caret = caret,
            calculator = calculator,
            spacing = FinoraSpacing.sm,
        ) {
            AccountPillRow(quickRowHidden = !quickAmounts, calculator, amountText, onAmountChange) { modifier -> Box(modifier) { pill() } }
        }
        if (note != null) {
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AmountEntryPad(
            amountText = amountText,
            scale = currency.scale,
            currencySymbol = currency.symbol,
            caret = caret,
            calculator = calculator,
            onAmountChange = onAmountChange,
            showQuickAmounts = quickAmounts,
        )
    }
}
