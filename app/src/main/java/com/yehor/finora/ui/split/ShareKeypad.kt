package com.yehor.finora.ui.split

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.SegmentedPill
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconSize
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.ui.operations.AmountCalculatorState
import com.yehor.finora.ui.operations.AmountCaret
import com.yehor.finora.ui.operations.AmountEntryPad
import com.yehor.finora.ui.operations.CalculatorToggle
import com.yehor.finora.ui.operations.EditorAmount
import com.yehor.finora.ui.operations.ExpressionLine
import com.yehor.finora.ui.operations.calculatorErrorText
import com.yehor.finora.ui.operations.rememberAmountCaret
import java.text.DecimalFormatSymbols

/**
 * The keypad half of a sheet that divides a bill: the share being edited in large digits, one-tap fractions and the app's amount
 * keypad. A tap between the digits places the caret. An account in another currency has two amounts side by side, the
 * share and what it gets or pays.
 */
@Composable
internal fun ShareKeypad(
    state: SplitSheetState,
    edit: ShareEdit,
    /** Whose part it is; null for mine. */
    person: Account?,
    /** Whose share it is. */
    caption: String,
    /** Over the amount in [person]'s currency, when that isn't the bill's. */
    recordedCaption: String,
    rates: RateTable,
    calculator: AmountCalculatorState,
    keyHeight: Dp,
) {
    val symbols = remember { DecimalFormatSymbols.getInstance() }
    val text = state.editText(rates)
    val caret = rememberAmountCaret(text, edit.accountId, edit.target, edit.unit)
    val currency = state.total.currency
    val foreign = person?.currency?.takeIf { it != currency }

    // A calculation that ends in an error must not leave its last valid part behind as the share.
    LaunchedEffect(calculator, calculator.active) {
        if (calculator.active) state.beginCalculation(text) else state.endCalculation()
    }
    DisposableEffect(calculator) { onDispose { if (calculator.hasError) state.undoCalculation() else state.endCalculation() } }
    val onChange: (String) -> Unit = { new ->
        if (!calculator.active && state.calculationStart == new) state.undoCalculation() else state.onText(new, rates)
    }
    // One handler for both, whichever of nested ones the window would ask first: the calculator, then the keypad.
    BackHandler { if (calculator.active) calculator.close()?.let(onChange) else state.close() }
    val toggle: @Composable () -> Unit = { CalculatorToggle(calculator, text, onChange) }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (foreign == null) {
            Caption(caption, calculator, symbols)
            ShareAmount(text, if (edit.unit == ShareUnit.PERCENT) "%" else currency.symbol, symbols, caret.takeUnless { calculator.active }, toggle)
        } else {
            if (calculator.active) Caption(caption, calculator, symbols)
            TwoAmounts(state, edit, caption, recordedCaption, currency, foreign, rates, symbols, caret.takeUnless { calculator.active })
        }
        AmountEntryPad(
            amountText = text,
            scale = when {
                edit.target == ShareTarget.RECORDED -> foreign?.scale ?: currency.scale
                edit.unit == ShareUnit.PERCENT -> SplitSheetState.PERCENT_SCALE
                else -> currency.scale
            },
            currencySymbol = currency.symbol,
            caret = caret,
            calculator = calculator,
            onAmountChange = onChange,
            showQuickAmounts = false,
            keyHeight = keyHeight,
            fresh = edit.typed == null,
            quickRow = {
                if (edit.target == ShareTarget.RECORDED && edit.accountId != null) {
                    RatePill(state, edit.accountId, rates, toggle)
                } else if (state.addsUp) {
                    // Nothing is divided, so there is no half of it.
                    Box(Modifier.fillMaxWidth(), Alignment.CenterEnd) { if (foreign != null) toggle() }
                } else {
                    FractionRow(state, edit, currency, onRule = { calculator.close(); state.endCalculation(); state.setRule(it) }, extra = if (foreign == null) null else toggle)
                }
            },
        )
    }
}

/** Whose share it is, or the calculator's expression while it is open. */
@Composable
private fun Caption(text: String, calculator: AmountCalculatorState, symbols: DecimalFormatSymbols) {
    if (calculator.active) {
        ExpressionLine(calculator, symbols)
        calculatorErrorText(calculator)?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    } else {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The amount of one part in the middle, [trailing] (the calculator's button) at the right edge. */
@Composable
internal fun ShareAmount(text: String, symbol: String, symbols: DecimalFormatSymbols, caret: AmountCaret?, trailing: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.size(FinoraSize.touch))
        Box(Modifier.weight(1f), Alignment.Center) { BigAmount(text, symbol, symbols, caret) }
        trailing()
    }
}

@Composable
private fun BigAmount(text: String, symbol: String, symbols: DecimalFormatSymbols, caret: AmountCaret?) {
    EditorAmount(sign = "", amountText = text, currencySymbol = symbol, symbols = symbols, isError = false, maxFontSize = MaterialTheme.typography.headlineLarge.fontSize, caret = caret)
}

/** "Denys's share 20.00 € → Recorded as debt 86 zł"; a tap on either one edits it. */
@Composable
private fun TwoAmounts(
    state: SplitSheetState,
    edit: ShareEdit,
    caption: String,
    recordedCaption: String,
    currency: Currency,
    foreign: Currency,
    rates: RateTable,
    symbols: DecimalFormatSymbols,
    caret: AmountCaret?,
) {
    val share = state.resolve(rates).people.find { it.accountId == edit.accountId } ?: return
    val text = state.editText(rates)
    val onShare = edit.target == ShareTarget.SHARE
    val unit = if (onShare && edit.unit == ShareUnit.PERCENT) "%" else currency.symbol
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AmountBox(caption, if (onShare) text else share.share.toPlainString(), unit, symbols, onShare, caret) { state.setTarget(ShareTarget.SHARE) }
        Icon(
            AppIcons.TransferDirection,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(IconSize.Small),
        )
        AmountBox(
            recordedCaption,
            if (onShare) share.recorded?.toPlainString().orEmpty() else text,
            foreign.symbol, symbols, !onShare, caret,
        ) { state.setTarget(ShareTarget.RECORDED) }
    }
}

@Composable
private fun RowScope.AmountBox(
    caption: String,
    text: String,
    symbol: String,
    symbols: DecimalFormatSymbols,
    selected: Boolean,
    caret: AmountCaret?,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = FinoraShape.lg
    Column(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(shape)
            .background(if (selected) scheme.primary.copy(alpha = FinoraAlpha.SUBTLE) else scheme.surfaceContainerLow)
            .then(if (selected) Modifier.border(FinoraSize.ring, scheme.primary, shape) else Modifier.border(hairline(MaterialTheme.finance.isDark), shape))
            .clickable(enabled = !selected, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { this.selected = selected }
            .padding(FinoraSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            caption,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.shrinkToFit(),
        )
        EditorAmount(
            sign = "", amountText = text, currencySymbol = symbol, symbols = symbols, isError = false,
            maxFontSize = MaterialTheme.typography.headlineSmall.fontSize, caret = caret.takeIf { selected },
        )
    }
}

/** Room for the symbol and "%"; the segments scroll at a large font scale. */
private val UnitWidth = 88.dp

/** Equal, ½, ⅓ and ¼ with one tap, and what typed digits mean. */
@Composable
internal fun FractionRow(
    state: SplitSheetState,
    edit: ShareEdit,
    currency: Currency,
    onRule: (ShareRule) -> Unit,
    extra: (@Composable () -> Unit)?,
) {
    val rule = state.ruleOf(edit.accountId)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterPill(stringResource(R.string.split_equal), active = rule == ShareRule.Equal, onClick = { onRule(ShareRule.Equal) })
            listOf(2, 3, 4).forEach { parts ->
                FilterPill(fractionGlyph(parts), active = rule == ShareRule.Fraction(parts), onClick = { onRule(ShareRule.Fraction(parts)) })
            }
            extra?.invoke()
        }
        SegmentedPill(
            options = listOf(currency.symbol, "%"),
            selected = edit.unit.ordinal,
            onSelect = { state.setUnit(ShareUnit.entries[it]) },
            modifier = Modifier.width(UnitWidth),
        )
    }
}

internal fun fractionGlyph(parts: Int): String = when (parts) {
    2 -> "½"
    3 -> "⅓"
    else -> "¼"
}

/** Goes back to the amount at the rate; lit while that is the amount. Nothing to go back to without a rate. */
@Composable
private fun RatePill(state: SplitSheetState, id: Long, rates: RateTable, toggle: @Composable () -> Unit) {
    val atRate = state.amountAtRate(id, rates)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(FinoraSize.touch))
        Box(Modifier.weight(1f), Alignment.Center) {
            if (atRate != null) {
                FilterPill(
                    stringResource(R.string.split_at_rate, atRate.format()),
                    active = state.resolve(rates).people.find { it.accountId == id }?.rate != null,
                    onClick = { state.useRate(rates) },
                )
            }
        }
        toggle()
    }
}
