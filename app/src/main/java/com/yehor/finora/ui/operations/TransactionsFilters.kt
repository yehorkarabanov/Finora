package com.yehor.finora.ui.operations

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.catalog.DotsSheetPreview
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.PickerGroup
import com.yehor.finora.designsystem.component.list.RowControl
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.sheet.DateRangeResult
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.RangeWheelsSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.pageMargin
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionSort
import com.yehor.finora.domain.tag.TagMatchMode
import com.yehor.finora.ui.common.AccountSelection
import com.yehor.finora.ui.common.AccountsPill
import com.yehor.finora.ui.common.AccountsSheet
import com.yehor.finora.ui.common.compactRangeLabel
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

// Filter row, search field, sort and date sheets of the Transactions screen.

internal fun TransactionSort.labelRes(): Int = when (this) {
    TransactionSort.DATE_DESC -> R.string.sort_date_desc
    TransactionSort.DATE_ASC -> R.string.sort_date_asc
    TransactionSort.AMOUNT_DESC -> R.string.sort_amount_desc
    TransactionSort.AMOUNT_ASC -> R.string.sort_amount_asc
}

/** The display currency named in the sort sheet's "at current rates" note, or null when the scope has one currency. */
internal fun TransactionsUiState.amountSortNoteCurrency(): Currency? =
    if (scopeCurrency == null) displayCurrency else null

/** The filter dimensions that differ from "no filter", counting the search text. */
internal fun TransactionFilter.activeCount(): Int = listOf(
    types.isNotEmpty(),
    accountIds.isNotEmpty(),
    categoryIds.isNotEmpty() || includeUncategorized,
    tagIds.isNotEmpty(),
    from != null || toExclusive != null,
    amount != null,
    text.isNotEmpty(),
).count { it }

@Composable
internal fun SortSheet(
    sort: TransactionSort,
    convertedTo: Currency?,
    onSelect: (TransactionSort) -> Unit,
    onDismiss: () -> Unit,
) {
    FinoraSheet(onDismiss) {
        SortOptions(sort, convertedTo) {
            onSelect(it)
            onDismiss()
        }
    }
}

@Composable
private fun ColumnScope.SortOptions(sort: TransactionSort, convertedTo: Currency?, onSelect: (TransactionSort) -> Unit) {
    SheetHeader(stringResource(R.string.sort_title))
    PickerGroup(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        TransactionSort.entries.forEachIndexed { index, option ->
            if (index > 0) FinoraDivider(start = ListRowInset, end = ListRowInset)
            SelectableRow(
                title = stringResource(option.labelRes()),
                selected = option == sort,
                onClick = { onSelect(option) },
                control = RowControl.Radio,
                controlAtStart = true,
                subtitle = if (option.isAmount && convertedTo != null) {
                    stringResource(R.string.sort_amount_converted, convertedTo.code)
                } else {
                    null
                },
            )
        }
    }
    Spacer(Modifier.height(FinoraSpacing.lg))
}

// ---- Filter bar ----

/**
 * One horizontally scrolling row of pills, one per filter dimension. An active pill shows its value in the
 * primary tint with a clear glyph; each opens a sheet for just that dimension. "Clear all" appears from two
 * active filters on.
 */
@Composable
internal fun FilterBar(
    state: TransactionsUiState,
    onFilterChange: (TransactionFilter) -> Unit,
    onOpenDate: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenTags: () -> Unit,
    onOpenSection: (FilterSection) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val filter = state.filter
    val accountUniverse = state.accounts.map { it.id }
    var showAccounts by rememberSaveable { mutableStateOf(false) }
    // An amount range needs one currency in scope; a tap on the dimmed pill explains why.
    var amountHint by rememberSaveable { mutableStateOf(false) }
    val amountEnabled = state.scopeCurrency != null
    LaunchedEffect(amountEnabled) { if (amountEnabled) amountHint = false }
    val reduceMotion = rememberReduceMotion()
    // The accounts pill arrives with the accounts, in front of «Тип операции». LazyRow keeps the
    // first visible key in place, which would leave the new pill off the left edge; bring it in.
    val rowState = rememberLazyListState()
    val showAccountsPill = state.accounts.size > 1
    LaunchedEffect(showAccountsPill) {
        // Index 0 or 1 depending on whether the row has re-measured yet; scrollToItem forgets the
        // tracked key, so index 0 is the accounts pill either way. A row the user scrolled stays put.
        if (showAccountsPill && rowState.firstVisibleItemIndex <= 1 && rowState.firstVisibleItemScrollOffset == 0) {
            rowState.scrollToItem(0)
        }
    }
    Column(modifier) {
    LazyRow(
        state = rowState,
        contentPadding = PaddingValues(horizontal = pageMargin, vertical = FinoraSpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showAccountsPill) {
            item(key = "accounts") {
                AccountsPill(
                    accounts = state.accounts,
                    excluded = AccountSelection.fromFilterIds(filter.accountIds, accountUniverse),
                    onClick = { showAccounts = true },
                )
            }
        }
        item(key = "type") {
            val names = filter.types.map { stringResource(it.labelRes()) }
            FilterPill(
                label = summarize(names) ?: stringResource(R.string.filter_type),
                active = names.isNotEmpty(),
                onClick = { onOpenSection(FilterSection.TYPE) },
                onClear = { onFilterChange(filter.copy(types = emptySet())) },
            )
        }
        item(key = "date") {
            FilterPill(
                label = dateLabel(filter) ?: stringResource(R.string.filter_date),
                active = filter.from != null || filter.toExclusive != null,
                onClick = onOpenDate,
                onClear = { onFilterChange(filter.copy(from = null, toExclusive = null)) },
            )
        }
        item(key = "categories") {
            val names = buildList {
                filter.categoryIds.forEach { id -> state.categories.find { it.id == id }?.let { add(it.name) } }
                if (filter.includeUncategorized) add(stringResource(R.string.picker_uncategorized))
            }
            FilterPill(
                label = summarize(names) ?: stringResource(R.string.filter_categories),
                active = names.isNotEmpty(),
                onClick = onOpenCategories,
                onClear = {
                    onFilterChange(filter.withoutCategories())
                },
            )
        }
        if (state.tags.isNotEmpty() || filter.tagIds.isNotEmpty()) {
            item(key = "tags") {
                val names = filter.tagIds.mapNotNull { id -> state.tags.find { it.id == id }?.let { "#${it.name}" } }
                val summary = summarize(names)
                FilterPill(
                    label = when {
                        summary == null -> stringResource(R.string.filter_tags)
                        // Make "must have every tag" visible without opening the sheet.
                        names.size > 1 && filter.tagMode == TagMatchMode.ALL -> stringResource(R.string.filter_tags_pill_all, summary)
                        else -> summary
                    },
                    active = names.isNotEmpty(),
                    onClick = onOpenTags,
                    onClear = { onFilterChange(filter.copy(tagIds = emptySet(), tagMode = TagMatchMode.ANY)) },
                )
            }
        }
        item(key = "amount") {
            FilterPill(
                label = amountLabel(filter) ?: stringResource(R.string.filter_amount_short),
                active = filter.amount != null,
                onClick = { if (amountEnabled) onOpenSection(FilterSection.AMOUNT) else amountHint = true },
                onClear = { onFilterChange(filter.copy(amount = null)) },
                enabled = amountEnabled,
                disabledReason = stringResource(R.string.filter_amount_disabled_hint),
            )
        }
        if (filter.activeCount() >= 2) {
            item(key = "clear_all") {
                FilterPill(label = stringResource(R.string.filter_clear_all), active = false, onClick = onClearAll)
            }
        }
    }
    AnimatedVisibility(
        visible = amountHint && !amountEnabled,
        enter = FinoraMotion.expandIn(reduceMotion),
        exit = FinoraMotion.collapseOut(reduceMotion),
    ) {
        Text(
            stringResource(R.string.filter_amount_disabled_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = FinoraSpacing.xl, vertical = FinoraSpacing.xs),
        )
    }
    }
    if (showAccounts) {
        AccountsSheet(
            accounts = state.accounts,
            layout = state.accountLayout,
            excluded = AccountSelection.fromFilterIds(filter.accountIds, accountUniverse),
            onChange = { onFilterChange(filter.copy(accountIds = AccountSelection.toFilterIds(it, accountUniverse))) },
            onDismiss = { showAccounts = false },
        )
    }
}

private fun OperationType.labelRes(): Int = when (this) {
    OperationType.INCOME -> R.string.filter_type_income
    OperationType.TRANSFER -> R.string.filter_type_transfers
    else -> R.string.filter_type_expenses
}

/** "Food", "Food +2", or null when nothing is selected. */
@Composable
private fun summarize(names: List<String>): String? = when (names.size) {
    0 -> null
    1 -> names.single()
    else -> stringResource(R.string.filter_more, names.first(), names.size - 1)
}

@Composable
internal fun dateLabel(filter: TransactionFilter): String? {
    if (filter.from == null && filter.toExclusive == null) return null
    val preset = DatePreset.entries.firstOrNull { it.range(LocalDate.now()) == (filter.from to filter.toExclusive) }
    if (preset != null) return stringResource(preset.labelRes)
    val format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    val fromDate = filter.from?.let { dateOf(it) }
    val toDate = filter.toExclusive?.let { dateOf(it - 1) }
    val from = fromDate?.format(format)
    val to = toDate?.format(format)
    return when {
        // Same compact format as the period pill on the analytics screens.
        fromDate != null && toDate != null -> compactRangeLabel(fromDate, toDate)
        from != null -> stringResource(R.string.filter_chip_date_from, from)
        else -> stringResource(R.string.filter_chip_date_to, to.orEmpty())
    }
}

@Composable
private fun amountLabel(filter: TransactionFilter): String? {
    val range = filter.amount ?: return null
    val min = range.minMinor?.let { Money(it, range.currency).format() }
    val max = range.maxMinor?.let { Money(it, range.currency).format() }
    return when {
        min != null && max != null -> stringResource(R.string.filter_chip_amount, min, max)
        min != null -> stringResource(R.string.filter_chip_amount_min, min)
        max != null -> stringResource(R.string.filter_chip_amount_max, max)
        else -> null
    }
}

// ---- Date filter ----

/** Quick date ranges. Each is `[from, toExclusive)` in local days; the end is the period end, not today. */
private enum class DatePreset(val labelRes: Int) {
    TODAY(R.string.period_today),
    THIS_WEEK(R.string.period_this_week),
    THIS_MONTH(R.string.period_this_month),
    LAST_MONTH(R.string.filter_date_last_month),
    LAST_30_DAYS(R.string.filter_date_last_30_days),
    THIS_YEAR(R.string.period_this_year),
    ;

    fun range(today: LocalDate): Pair<Long, Long> {
        val (from, to) = when (this) {
            TODAY -> today to today
            THIS_WEEK -> {
                val start = today.with(TemporalAdjusters.previousOrSame(WeekFields.of(Locale.getDefault()).firstDayOfWeek))
                start to start.plusDays(6)
            }
            THIS_MONTH -> today.withDayOfMonth(1) to today.with(TemporalAdjusters.lastDayOfMonth())
            LAST_MONTH -> {
                val start = today.minusMonths(1).withDayOfMonth(1)
                start to start.with(TemporalAdjusters.lastDayOfMonth())
            }
            LAST_30_DAYS -> today.minusDays(29) to today
            THIS_YEAR -> today.withDayOfYear(1) to today.with(TemporalAdjusters.lastDayOfYear())
        }
        return startOfDayMillis(from) to endExclusiveMillis(to)
    }
}

/** Sheet start value from a filter's local days; null ends become full ranges, clamped to today. */
internal fun customRangeInitial(from: LocalDate?, toInclusive: LocalDate?, today: LocalDate): DateRangeResult = when {
    from != null && toInclusive != null -> {
        val end = minOf(toInclusive, today)
        DateRangeResult.Days(minOf(from, end), end)
    }
    from != null -> DateRangeResult.Days(minOf(from, today), today)
    toInclusive != null -> minOf(toInclusive, today).let { DateRangeResult.Days(it, it) }
    else -> YearMonth.from(today).let { DateRangeResult.Months(it, it) }
}

/** Filter instants [from, toExclusive) for a sheet result. Months end on the last day of `to`. */
internal fun filterRange(result: DateRangeResult): Pair<Long, Long> = when (result) {
    is DateRangeResult.Months -> startOfDayMillis(result.from.atDay(1)) to endExclusiveMillis(result.to.atEndOfMonth())
    is DateRangeResult.Days -> startOfDayMillis(result.start) to endExclusiveMillis(result.end)
}

/** A radio list of quick ranges plus "Custom range…" (design system §5.2, §6: sheets for choosing). */
@Composable
internal fun DateFilterSheet(
    filter: TransactionFilter,
    earliest: LocalDate?,
    onApply: (from: Long?, toExclusive: Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    val today = remember { LocalDate.now() }
    val current = filter.from to filter.toExclusive
    val selectedPreset = DatePreset.entries.firstOrNull { it.range(today) == current }
    val isAny = filter.from == null && filter.toExclusive == null
    var showPicker by rememberSaveable { mutableStateOf(false) }

    if (!showPicker) {
        FinoraSheet(onDismiss) {
            DateOptions(
                today,
                selected = selectedPreset,
                isAny = isAny,
                customLabel = dateLabel(filter),
                onApply = { from, to ->
                    onApply(from, to)
                    onDismiss()
                },
                onCustom = { showPicker = true },
            )
        }
    } else {
        // Local day <-> filter instants: `from` is the start of the first day, `toExclusive` the start of the day
        // after the last one, so the inclusive end day is dateOf(toExclusive - 1).
        RangeWheelsSheet(
            initial = customRangeInitial(filter.from?.let { dateOf(it) }, filter.toExclusive?.let { dateOf(it - 1) }, today),
            today = today,
            earliest = earliest,
            quickOptions = emptyList(),
            onConfirm = { result ->
                val (from, to) = filterRange(result)
                onApply(from, to)
                onDismiss()
            },
            // Cancelling goes back to the list of quick ranges.
            onDismiss = { showPicker = false },
            showExactDates = true,
        )
    }
}

@Composable
private fun ColumnScope.DateOptions(
    today: LocalDate,
    selected: DatePreset?,
    isAny: Boolean,
    customLabel: String?,
    onApply: (Long?, Long?) -> Unit,
    onCustom: () -> Unit,
) {
    SheetHeader(stringResource(R.string.filter_date))
    PickerGroup(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        DateOption(stringResource(R.string.filter_date_any), selected = isAny) { onApply(null, null) }
        DatePreset.entries.forEach { preset ->
            FinoraDivider(start = ListRowInset, end = ListRowInset)
            DateOption(stringResource(preset.labelRes), selected = preset == selected) {
                val (from, to) = preset.range(today)
                onApply(from, to)
            }
        }
        FinoraDivider(start = ListRowInset, end = ListRowInset)
        val customSelected = !isAny && selected == null
        DateOption(
            stringResource(R.string.period_custom_range),
            selected = customSelected,
            supporting = if (customSelected) customLabel else null,
        ) { onCustom() }
    }
    Spacer(Modifier.height(FinoraSpacing.lg))
}

@Composable
private fun DateOption(label: String, selected: Boolean, supporting: String? = null, onClick: () -> Unit) {
    SelectableRow(
        title = label,
        selected = selected,
        onClick = onClick,
        control = RowControl.Radio,
        controlAtStart = true,
        subtitle = supporting,
    )
}

@Preview(widthDp = 360, heightDp = 300, name = "Order of the transactions")
@Composable
private fun SortOptionsPreview() = DotsSheetPreview(dark = true) { SortOptions(TransactionSort.AMOUNT_DESC, CurrencyRegistry.get("PLN")) {} }

@Preview(widthDp = 360, heightDp = 480, name = "Dates to filter by")
@Composable
private fun DateOptionsPreview() = DotsSheetPreview(dark = false) {
    DateOptions(LocalDate.of(2026, 12, 16), null, isAny = false, customLabel = "5 – 16 Dec 2026", onApply = { _, _ -> }, onCustom = {})
}
