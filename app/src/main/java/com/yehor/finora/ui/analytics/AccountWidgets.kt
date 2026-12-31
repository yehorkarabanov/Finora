package com.yehor.finora.ui.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.widget.DatedFigureTile
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.component.widget.WidgetRow
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.mark
import com.yehor.finora.domain.analytics.AccountFigures
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.money.AmountDecimals
import com.yehor.finora.domain.money.AmountSigns
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.money.shownAmount
import com.yehor.finora.domain.operation.TransactionFilter

// The statistics of one account as widgets: what AccountFlowList says in a look without them.

private fun whole(money: Money, signs: AmountSigns, symbol: Boolean = true): String =
    shownAmount(money.amountMinor, money.currency, signs, AmountDecimals.None, symbol = symbol)

/** "+2 440 zł for the period · was 21 870 zł" under the balance. */
@Composable
internal fun NetChangeLine(figures: AccountFigures, isDebt: Boolean) {
    val start = whole(figures.balanceAtStart, AmountSigns.Minus)
    val net = figures.netChange
    val finance = MaterialTheme.finance
    val text = if (net == null || net.amountMinor == 0L) {
        buildAnnotatedString { append(stringResource(if (net == null) R.string.stats_account_was else R.string.stats_account_unchanged, start)) }
    } else {
        val change = whole(net, AmountSigns.LongMinus)
        val said = stringResource(R.string.stats_account_net_change, change, start)
        val color = when {
            // Lending money is not income, and being repaid is not a loss.
            isDebt -> Color.Unspecified
            net.amountMinor > 0 -> finance.income
            else -> finance.negative
        }
        val at = said.indexOf(change)
        buildAnnotatedString {
            append(said.substring(0, at))
            withStyle(SpanStyle(color = color)) { append(change) }
            append(said.substring(at + change.length))
        }
    }
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The flows that get a tile, in pairs: income with expenses when there is any of them, then the rest that is not zero. */
internal fun accountTiles(figures: AccountFigures): List<List<AccountFlowRow>> {
    val rows = accountFlowRows(figures).filter { it.flow != AccountFlow.START }
    val (main, rest) = rows.partition { it.flow.categoryMeasure != null }
    val pair = if (main.isEmpty()) {
        emptyList()
    } else {
        listOf(AccountFlow.INCOME to figures.income, AccountFlow.EXPENSES to -figures.expense).map { (flow, money) ->
            main.find { it.flow == flow } ?: AccountFlowRow(flow, money, emptySet())
        }
    }
    val order = listOf(AccountFlow.TRANSFERS_IN, AccountFlow.TRANSFERS_OUT, AccountFlow.PAID_FOR_ACCOUNT, AccountFlow.PAID_FOR_OTHERS, AccountFlow.INITIAL)
    return (pair + rest.sortedBy { order.indexOf(it.flow) }).chunked(2)
}

@Composable
internal fun AccountTiles(
    loaded: AccountAnalyticsUiState.Loaded,
    figures: AccountFigures,
    onShowAll: (TransactionFilter) -> Unit,
    onOpenCategories: (Measure) -> Unit,
) {
    val rows = accountTiles(figures)
    if (rows.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(WidgetGap)) {
        rows.forEach { pair ->
            val tile = @Composable { row: AccountFlowRow, modifier: Modifier -> AccountTile(row, loaded, onShowAll, onOpenCategories, modifier) }
            if (pair.size == 2) WidgetRow({ tile(pair[0], Modifier) }, { tile(pair[1], Modifier) }) else tile(pair.single(), Modifier.fillMaxWidth())
        }
    }
}

/** One flow. Income and expenses open their categories, the others their transactions; nothing opens on a zero. */
@Composable
private fun AccountTile(
    row: AccountFlowRow,
    loaded: AccountAnalyticsUiState.Loaded,
    onShowAll: (TransactionFilter) -> Unit,
    onOpenCategories: (Measure) -> Unit,
    modifier: Modifier,
) {
    val measure = row.flow.categoryMeasure
    val label = stringResource(
        when (row.flow) {
            AccountFlow.INCOME -> R.string.stats_account_income
            AccountFlow.EXPENSES -> R.string.stats_account_expense
            AccountFlow.TRANSFERS_IN, AccountFlow.TRANSFERS_OUT -> R.string.stats_measure_moved
            AccountFlow.PAID_FOR_OTHERS, AccountFlow.PAID_FOR_ACCOUNT -> R.string.stats_account_paid_for
            AccountFlow.INITIAL, AccountFlow.START -> R.string.stats_account_initial_balance
        },
    )
    val below = when (row.flow) {
        AccountFlow.INCOME, AccountFlow.EXPENSES -> {
            val count = (if (measure == Measure.INCOME) loaded.income else loaded.expense).total.operationCount
            pluralStringResource(R.plurals.analytics_operations, count, count)
        }
        AccountFlow.TRANSFERS_IN -> stringResource(R.string.stats_account_moved_in)
        AccountFlow.TRANSFERS_OUT -> stringResource(R.string.stats_account_moved_out)
        AccountFlow.PAID_FOR_OTHERS -> stringResource(R.string.stats_account_for_others)
        AccountFlow.PAID_FOR_ACCOUNT -> stringResource(R.string.stats_account_for_it)
        AccountFlow.INITIAL, AccountFlow.START -> ""
    }
    // The label of income and expenses says the sign.
    val money = if (row.flow == AccountFlow.EXPENSES) -row.money else row.money
    val signs = if (measure != null) AmountSigns.Minus else AmountSigns.Both
    DatedFigureTile(
        label,
        whole(money, signs, symbol = false),
        below,
        spoken = listOf(label, whole(money, signs), below).filter { it.isNotEmpty() }.joinToString(),
        modifier = modifier,
        dot = when (row.flow) {
            AccountFlow.INCOME -> MaterialTheme.finance.income
            AccountFlow.EXPENSES -> MaterialTheme.mark
            else -> null
        },
        symbol = money.currency.symbol,
        onClick = when {
            money.amountMinor == 0L -> null
            measure != null -> ({ onOpenCategories(measure) })
            else -> ({ onShowAll(loaded.filter.copy(types = row.types)) })
        },
    )
}

/** Where the money of the period went, or where it came from on an account that nothing is spent from. */
@Composable
internal fun AccountCategories(loaded: AccountAnalyticsUiState.Loaded, onShowAll: (TransactionFilter) -> Unit, onEnter: (Measure, Long) -> Unit) {
    val (measure, report) = when {
        loaded.expense.lines.isNotEmpty() -> Measure.EXPENSE to loaded.expense
        loaded.income.lines.isNotEmpty() -> Measure.INCOME to loaded.income
        else -> return
    }
    CategoryCard(
        report = report,
        measure = measure,
        base = loaded.filter,
        compare = false,
        categories = loaded.env.categories,
        // A category opens in the sheet, which has the levels under it.
        onEnter = { onEnter(measure, it) },
        onBack = {},
        onOpen = onShowAll,
        brief = true,
    )
}
