package com.yehor.finora.ui.operations

import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.EmptyState
import com.yehor.finora.designsystem.component.display.LabeledFigure
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.layout.BlurScope
import com.yehor.finora.designsystem.component.layout.CardEdge
import com.yehor.finora.designsystem.component.layout.RoundTop
import com.yehor.finora.designsystem.component.layout.StickyBar
import com.yehor.finora.designsystem.component.layout.blurSource
import com.yehor.finora.designsystem.component.list.FinoraVerticalDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListSlice
import com.yehor.finora.designsystem.component.list.SliceHeader
import com.yehor.finora.designsystem.component.list.SliceOuterRadius
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.listItemMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.pageMargin
import com.yehor.finora.designsystem.theme.widgets
import com.yehor.finora.domain.money.AmountSigns
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.money.shownAmount
import com.yehor.finora.domain.operation.CurrencySummary
import com.yehor.finora.domain.operation.DayGroup
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.operation.dayAmount
import com.yehor.finora.ui.accounts.NotIncludedLine
import com.yehor.finora.ui.accounts.formatDate
import com.yehor.finora.ui.common.TransactionRow
import com.yehor.finora.ui.navigation.ShellFabClearance
import com.yehor.finora.ui.navigation.shellBottomPadding
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private const val MINUS = "−"

/** How many rows of a list without day headers (amount sort) share one card. */
private const val HEADERLESS_CHUNK = 20

/** The rows the list shows, decoupled from Paging so the list can be previewed and tested. */
internal class RowSource(
    val count: Int,
    /** Reads a row without asking Paging to load around it. */
    val peek: (Int) -> TransactionListRow?,
    /** Reads a row and lets Paging prefetch around it. */
    val get: (Int) -> TransactionListRow?,
    /** True once the last page is loaded; until then the last day may be incomplete. */
    val endReached: Boolean,
)

/** One card of the list: a day (with its header) or, for sorts that drop day headers, a chunk of rows. */
internal data class ListSection(
    val key: String,
    val group: DayGroup?,
    val start: Int,
    val endExclusive: Int,
    val net: Money?,
)

/** Splits the flat header/entry rows into cards. */
internal fun buildSections(source: RowSource, chunk: Int = HEADERLESS_CHUNK, accountIds: Set<Long> = emptySet()): List<ListSection> {
    val sections = mutableListOf<ListSection>()
    var i = 0
    while (i < source.count) {
        val row = source.peek(i)
        var j = i + 1
        if (row is TransactionListRow.Header) {
            while (j < source.count && source.peek(j) !is TransactionListRow.Header) j++
            val items = (i + 1 until j).mapNotNull { (source.peek(it) as? TransactionListRow.Entry)?.item }
            // The last day may still be getting rows from the next page, so its total is not final.
            val complete = j < source.count || source.endReached
            sections += ListSection(row.key, row.group, i + 1, j, if (complete) dayNet(items, accountIds) else null)
        } else {
            while (j < source.count && j - i < chunk && source.peek(j) !is TransactionListRow.Header) j++
            sections += ListSection("chunk_${row?.key ?: i}", null, i, j, null)
        }
        i = j
    }
    return sections
}

/**
 * Net of the day's income and expenses in their own currency, or null when the day has none or mixes
 * currencies (never add different currencies). Transfers and other people's shares move money between accounts and are
 * left out; [accountIds] are the chosen accounts, none for all.
 */
internal fun dayNet(items: List<TransactionItem>, accountIds: Set<Long> = emptySet()): Money? {
    val amounts = items.mapNotNull { dayAmount(it, accountIds) }
    // A bill paid entirely for others adds nothing, in whatever currency.
    val currency = (amounts.firstOrNull { it.amountMinor != 0L } ?: amounts.firstOrNull())?.currency ?: return null
    if (amounts.any { it.amountMinor != 0L && it.currency != currency }) return null
    return Money(amounts.sumOf { it.amountMinor }, currency)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TransactionsList(
    state: TransactionsUiState,
    source: RowSource,
    listState: LazyListState,
    onOpenTransaction: (TransactionItem) -> Unit,
    modifier: Modifier = Modifier,
    /** What the top says without a filter, in a look that always has totals there. */
    month: MonthSummary? = null,
    /** A tap on the date of a day, in a look whose days are cards. */
    onDay: ((LocalDate) -> Unit)? = null,
    opening: DayOpening = remember { DayOpening() },
) {
    val inWidgets = MaterialTheme.widgets
    // Keyed on the source's identity: TransactionsScreen builds a new RowSource on every recomposition (an in-place edit
    // included), so sections are rebuilt then and a day net never goes stale. Recompositions of this list alone reuse them.
    val accountIds = state.filter.accountIds
    val sections = remember(source, accountIds) { buildSections(source, accountIds = accountIds) }
    // While the days open, they are what moves.
    val reduceMotion = rememberReduceMotion() || opening.isRunning
    val density = LocalDensity.current
    val corner = SliceOuterRadius
    // Where the header of each day is: its rows end there.
    val edges = remember { HashMap<String, CardEdge>() }
    BlurScope { RoundTop(modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().endsOpening(opening), state = listState, contentPadding = PaddingValues(top = FinoraSpacing.xs, bottom = shellBottomPadding + FinoraSpacing.sm + ShellFabClearance)) {
            if (inWidgets) {
                // Always there, if only empty: the list keeps its first item in place, and totals that come later would be above it.
                item(key = "summary", contentType = "summary") {
                    SummaryWidget(state, month, listItemMotion(reduceMotion).padding(horizontal = pageMargin).blurSource())
                }
            } else if (state.filter.isActive && state.summary.isNotEmpty()) {
                item(key = "summary", contentType = "summary") {
                    SummaryCard(state, listItemMotion(reduceMotion).padding(horizontal = pageMargin, vertical = FinoraSpacing.sm).blurSource())
                }
            }
            sections.forEachIndexed { day, section ->
                // The place of its first row; the date is right before it.
                val start = section.start
                if (section.group != null) {
                    stickyHeader(key = section.key, contentType = "dayHeader") {
                        if (inWidgets) {
                            // No more than the corners need, so a long scroll does not compose the header again.
                            val behind by remember(listState, section.key, density) {
                                derivedStateOf { with(density) { listState.behindHeader(section.key).toDp() }.coerceAtMost(corner) }
                            }
                            SliceHeader(behind, Modifier.padding(horizontal = pageMargin).opensWithDay(opening, start, day, row = -1, corner).padding(top = WidgetGap), edges.getOrPut(section.key, ::CardEdge)) {
                                val date = section.group.date()
                                DayFigure(date, section.net, onClick = onDay?.let { { it(date) } })
                            }
                        } else {
                            DayHeader(section.group, section.net)
                        }
                    }
                }
                val rowCount = section.endExclusive - start
                // The day itself is the first slice of its card.
                val above = if (inWidgets && section.group != null) 1 else 0
                items(
                    count = rowCount,
                    key = { source.peek(start + it)?.key ?: "row_${start + it}" },
                    contentType = { "txRow" },
                ) { i ->
                    // get() (not peek) so Paging prefetches around the rows that are actually composed.
                    val entry = source.get(start + i) as? TransactionListRow.Entry ?: return@items
                    ListSlice(
                        index = i + above,
                        count = rowCount + above,
                        divided = !inWidgets,
                        header = if (above == 1) edges.getOrPut(section.key, ::CardEdge) else null,
                        // Added, deleted or moved rows slide their neighbours into place instead of jumping. No fade-in:
                        // a paged placeholder that loads gets a new key without being a new row.
                        modifier = listItemMotion(reduceMotion, fadeIn = false)
                            .fillMaxWidth()
                            .padding(horizontal = pageMargin)
                            .opensWithDay(opening, start + i + 1, day, i, corner)
                            .padding(top = if (i == 0 && section.group == null) (if (inWidgets) WidgetGap else FinoraSpacing.sm) else 0.dp),
                    ) {
                        Box(Modifier.lightsWithDay(opening, day, i)) {
                            TransactionRow(item = entry.item, onClick = { onOpenTransaction(entry.item) }, accountIds = accountIds, showShares = true, brief = inWidgets)
                        }
                    }
                }
            }
        }
    } }
}

/** How far, in px, the rows have gone behind the header with [key], which is held at the top; 0 where it stands over them. */
private fun LazyListState.behindHeader(key: String): Int {
    val items = layoutInfo.visibleItemsInfo
    val header = items.find { it.key == key } ?: return 0
    if (header.offset > 0) return 0
    val next = items.filter { it.index > header.index }.minByOrNull { it.index } ?: return header.size
    return (header.offset + header.size - next.offset).coerceAtLeast(0)
}

// ---- Day header ----

/** The day a group is about. */
internal fun DayGroup.date(today: LocalDate = LocalDate.now()): LocalDate = when (this) {
    DayGroup.Today -> today
    DayGroup.Yesterday -> today.minusDays(1)
    is DayGroup.Date -> localDate
}

@Composable
private fun DayHeader(group: DayGroup, net: Money?) {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    // Locale-aware field order ("Nov 10" / "10 нояб.").
    val format = remember(locale) { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale) }
    val yearFormat = remember(locale) { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "yMMMd"), locale) }
    val today = LocalDate.now()
    val text = when (group) {
        DayGroup.Today -> stringResource(R.string.transactions_day_today) + " · " + today.format(format)
        DayGroup.Yesterday -> stringResource(R.string.transactions_day_yesterday) + " · " + today.minusDays(1).format(format)
        is DayGroup.Date ->
            group.localDate.format(if (group.localDate.year == today.year) format else yearFormat)
    }
    StickyBar {
        Overline(text, Modifier.weight(1f), heading = true, quiet = true)
        if (net != null) {
            val minor = net.amountMinor
            val amount = shownAmount(minor, net.currency, AmountSigns.LongMinus)
            AmountText(
                amount,
                AmountSmallStyle,
                when {
                    minor > 0 -> MaterialTheme.finance.dayIncome
                    minor < 0 -> MaterialTheme.finance.dayExpense
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                animate = false,
            )
        }
    }
}

// ---- Summary ----

/** Totals of what the filter matches: income, expenses and net per currency, plus an estimate across currencies. */
@Composable
internal fun SummaryCard(state: TransactionsUiState, modifier: Modifier = Modifier) {
    val count = state.summary.sumOf { it.operationCount }
    GroupedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = FinoraSpacing.xs, vertical = FinoraSpacing.md), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
            Text(
                pluralStringResource(R.plurals.analytics_operations, count, count),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = FinoraSpacing.md)
                    .semantics { heading() },
            )
            val multiCurrency = state.summary.size > 1
            state.summary.forEach { summary ->
                SummaryRow(summary, showCurrency = multiCurrency)
                PaidForLines(summary, state)
            }
            state.convertedSummary?.let { converted ->
                val display = (converted.net ?: converted.income ?: converted.expense)?.currency
                if (display != null) {
                    // Same figures as the rows above, in the display currency.
                    SummaryFigures(
                        label = stringResource(R.string.transactions_summary_all_in, display.code),
                        currency = display,
                        income = converted.income?.amountMinor,
                        expense = converted.expense?.amountMinor,
                        net = converted.net?.amountMinor,
                        converted = true,
                    )
                }
                Column(Modifier.padding(horizontal = FinoraSpacing.md), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
                    if (display == null) {
                        Text(
                            stringResource(R.string.valuation_unavailable),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (converted.outdated) {
                        Text(
                            stringResource(R.string.valuation_outdated, formatDate(converted.oldestFetchedAt)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    NotIncludedLine(converted.excluded)
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(summary: CurrencySummary, showCurrency: Boolean) {
    SummaryFigures(
        label = if (showCurrency) summary.currency.code else null,
        currency = summary.currency,
        income = summary.income.amountMinor,
        expense = summary.expense.amountMinor,
        net = summary.income.amountMinor - summary.expense.amountMinor,
    )
}

/** What was paid for others under a currency's figures: neither spending nor income, so in a plain color. */
@Composable
internal fun PaidForLines(summary: CurrencySummary, state: TransactionsUiState, inset: Dp = FinoraSpacing.md) {
    if (summary.paidForOthers.amountMinor > 0) {
        PaidForLine(stringResource(R.string.paid_for_others), MINUS + summary.paidForOthers.format(), inset)
    }
    if (summary.paidForDebts.amountMinor > 0) {
        val debt = state.accounts.singleOrNull { it.id in state.filter.accountIds }
        PaidForLine(
            if (debt != null) stringResource(R.string.paid_for_account, debt.name) else stringResource(R.string.paid_for_debts),
            "+" + summary.paidForDebts.format(),
            inset,
        )
    }
}

@Composable
private fun PaidForLine(label: String, amount: String, inset: Dp) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = inset).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AmountText(amount, AmountSmallStyle, MaterialTheme.colorScheme.onSurface, animate = false)
    }
}

/** Income, expenses and net side by side under an optional [label]; a missing figure shows a dash. */
@Composable
private fun SummaryFigures(label: String?, currency: Currency, income: Long?, expense: Long?, net: Long?, converted: Boolean = false) {
    fun figure(minor: Long) = shownAmount(minor, currency, AmountSigns.LongMinus, converted = converted)
    val netText = net?.let(::figure) ?: DASH
    val netColor = when {
        net == null || net == 0L -> MaterialTheme.colorScheme.onSurface
        net > 0 -> MaterialTheme.finance.income
        else -> MaterialTheme.finance.expense
    }
    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
        if (label != null) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = FinoraSpacing.md),
            )
        }
        Row(Modifier.fillMaxWidth()) {
            SummaryFigure(
                stringResource(R.string.transactions_summary_income_label),
                income?.let(::figure) ?: DASH,
                MaterialTheme.finance.income,
                Modifier.weight(1f),
            )
            FinoraVerticalDivider(Modifier.align(Alignment.CenterVertically))
            SummaryFigure(
                stringResource(R.string.transactions_summary_expense_label),
                expense?.let { figure(-it) } ?: DASH,
                MaterialTheme.colorScheme.onSurface,
                Modifier.weight(1f),
            )
            FinoraVerticalDivider(Modifier.align(Alignment.CenterVertically))
            SummaryFigure(stringResource(R.string.dashboard_net), netText, netColor, Modifier.weight(1f))
        }
    }
}

private const val DASH = "—"

@Composable
private fun SummaryFigure(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    LabeledFigure(
        label,
        value = { AmountText(value, AmountStyle, color, animate = false) },
        modifier = modifier.padding(horizontal = FinoraSpacing.sm),
    )
}

// ---- Empty ----

@Composable
internal fun TransactionsEmptyState(filtered: Boolean, onClearFilters: () -> Unit, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    EmptyState(
        icon = if (filtered) AppIcons.SearchEmpty else AppIcons.Receipt,
        title = stringResource(if (filtered) R.string.transactions_empty_filter_title else R.string.transactions_empty_title),
        body = stringResource(if (filtered) R.string.transactions_empty_filter_body else R.string.transactions_empty_body),
        modifier = modifier,
        actionLabel = stringResource(if (filtered) R.string.transactions_clear_filters else R.string.transactions_add),
        onAction = if (filtered) onClearFilters else onAdd,
        actionIcon = if (filtered) AppIcons.Close else AppIcons.Add,
    )
}
