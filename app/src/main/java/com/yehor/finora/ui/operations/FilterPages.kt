package com.yehor.finora.ui.operations

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.catalog.DotsSheetPreview
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.input.CalendarLogic
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.InlineTextField
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.input.SegmentedPill
import com.yehor.finora.designsystem.component.layout.PillFlow
import com.yehor.finora.designsystem.component.layout.isLowScreen
import com.yehor.finora.designsystem.component.list.FinoraVerticalDivider
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.list.ValueRow
import com.yehor.finora.designsystem.component.list.fadesBelow
import com.yehor.finora.designsystem.component.sheet.ChoicePage
import com.yehor.finora.designsystem.component.sheet.PeriodWheelsContent
import com.yehor.finora.designsystem.component.sheet.QuickRange
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.AmountRange
import com.yehor.finora.domain.operation.FilterCodec
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.tag.Tag
import com.yehor.finora.domain.tag.TagMatchMode
import com.yehor.finora.ui.analytics.quickRange
import com.yehor.finora.ui.common.AccountSelection
import com.yehor.finora.ui.common.AccountsPage
import com.yehor.finora.ui.common.TagBadge
import com.yehor.finora.ui.common.monthsOrDaysLabel
import java.time.LocalDate

// The filter sheets of a look with dots. Each is a [ChoicePage]; the filters of the statistics are several pages in one sheet.

private val Kinds = listOf(OperationType.EXPENSE, OperationType.INCOME, OperationType.TRANSFER)

private fun TransactionFilter.toggleType(type: OperationType) = copy(types = if (type in types) types - type else types + type)

/** The amounts are not kept: only the page of the amount edits them, and it has its own text. */
private val FilterSaver = Saver<TransactionFilter, String>({ FilterCodec.encode(it) }, FilterCodec::decode)

internal enum class FilterStep { LINES, ACCOUNTS, CATEGORIES, PERIOD }

/**
 * The type as pills, then the accounts, the categories and the period as lines with what is chosen. A line changes the sheet
 * in place, and the arrow, "Done" or system back return from it. Nothing is applied before the "Done" of the first page.
 * The period comes with the [filter] and cannot be left out: "Reset" brings back the one the sheet was opened with.
 */
@Composable
internal fun FilterSteps(
    filter: TransactionFilter,
    accounts: List<Account>,
    accountLayout: AccountLayout,
    categories: List<Category>,
    earliest: LocalDate?,
    onApply: (TransactionFilter) -> Unit,
    modifier: Modifier = Modifier,
    firstStep: FilterStep = FilterStep.LINES,
) {
    var current by rememberSaveable(stateSaver = FilterSaver) { mutableStateOf(filter) }
    var step by rememberSaveable { mutableStateOf(firstStep) }
    val tree = remember(categories) { CategoryTree(categories) }
    val universe = accounts.map { it.id }
    val today = remember { LocalDate.now() }
    val back = { step = FilterStep.LINES }
    BackHandler(step != FilterStep.LINES, back)

    val reduceMotion = rememberReduceMotion()
    AnimatedContent(step, modifier, transitionSpec = { FinoraMotion.fadeThrough(reduceMotion) }, label = "filterStep") { shown ->
        when (shown) {
            FilterStep.LINES -> {
                val cleared = current.resetSections(setOf(FilterSection.TYPE, FilterSection.ACCOUNT, FilterSection.CATEGORY))
                    .copy(from = filter.from, toExclusive = filter.toExclusive)
                ChoicePage(
                    stringResource(R.string.filter_title),
                    onDone = { onApply(current.copy(amount = filter.amount, text = filter.text).normalizeTypes()) },
                    onReset = if (cleared != current) ({ current = cleared }) else null,
                ) {
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(FinoraSpacing.sm)) {
                        PillFlow(Modifier.padding(bottom = FinoraSpacing.sm)) {
                            Kinds.forEach { type ->
                                FilterPill(stringResource(type.kindRes()), active = type in current.types, strong = true, onClick = { current = current.toggleType(type) })
                            }
                        }
                        val excluded = AccountSelection.fromFilterIds(current.accountIds, universe)
                        val included = accounts.filter { AccountSelection.isIncluded(it.id, excluded) }.map { it.name }
                        ValueRow(
                            stringResource(R.string.filter_accounts),
                            when {
                                excluded.isEmpty() -> null
                                included.isEmpty() -> stringResource(R.string.filter_no_accounts_selected)
                                else -> namesInShort(included)
                            } ?: stringResource(R.string.filter_type_all),
                            chosen = excluded.isNotEmpty(),
                        ) { step = FilterStep.ACCOUNTS }
                        val names = categoryNames(current, tree)
                        ValueRow(
                            stringResource(R.string.filter_categories),
                            if (names.isEmpty()) stringResource(R.string.filter_type_all) else namesInShort(names),
                            chosen = names.isNotEmpty(),
                        ) { step = FilterStep.CATEGORIES }
                        val from = current.from?.let { dateOf(it) }
                        val to = current.toExclusive?.let { dateOf(it - 1) }
                        ValueRow(
                            stringResource(R.string.filter_period),
                            if (from != null && to != null) monthsOrDaysLabel(from, to, today, LocalConfiguration.current.locales[0])
                            else dateLabel(current) ?: stringResource(R.string.filter_date_any),
                            chosen = from != null || to != null,
                        ) { step = FilterStep.PERIOD }
                    }
                }
            }
            FilterStep.ACCOUNTS -> AccountsPage(
                accounts,
                accountLayout,
                AccountSelection.fromFilterIds(current.accountIds, universe),
                onChange = { current = current.copy(accountIds = AccountSelection.toFilterIds(it, universe)) },
                onDone = back,
                onBack = back,
            )
            FilterStep.CATEGORIES -> CategoryChecksPage(current, tree, { current = it }, onDone = back, onBack = back)
            FilterStep.PERIOD -> PeriodStep(current, today, earliest, back) { from, to ->
                current = current.copy(from = from, toExclusive = to)
                back()
            }
        }
    }
}

@Composable
private fun PeriodStep(filter: TransactionFilter, today: LocalDate, earliest: LocalDate?, onBack: () -> Unit, onApply: (Long, Long) -> Unit) {
    val firstDayOfWeek = CalendarLogic.firstDayOfWeek(LocalConfiguration.current.locales[0])
    val quick = listOf(
        PeriodKind.TODAY to R.string.period_today,
        PeriodKind.WEEK to R.string.period_week,
        PeriodKind.MONTH to R.string.period_month,
        PeriodKind.YEAR to R.string.period_year,
    )
    PeriodWheelsContent(
        initial = customRangeInitial(filter.from?.let { dateOf(it) }, filter.toExclusive?.let { dateOf(it - 1) }, today),
        today = today,
        earliest = earliest,
        quickOptions = quick.map { (kind, name) ->
            val range = quickRange(kind, today, firstDayOfWeek)
            val (from, to) = filterRange(range)
            QuickRange(stringResource(name), range, chosen = from == filter.from && to == filter.toExclusive) { onApply(from, to) }
        },
        // On its side a phone is lower than the wheels.
        modifier = Modifier.verticalScroll(rememberScrollState()),
        onConfirm = { result -> filterRange(result).let { (from, to) -> onApply(from, to) } },
        showExactDates = true,
        onBack = onBack,
    )
}

/** What is chosen, from the top of the list down; of a parent that is chosen whole only its own name. */
@Composable
internal fun categoryNames(filter: TransactionFilter, tree: CategoryTree): List<String> {
    val none = stringResource(R.string.picker_uncategorized)
    return remember(filter, tree, none) {
        // In the order of the tree, which is the order of the record.
        val ids = filter.withChosen(filter.chosenCategories(tree), tree).categoryIds
        ids.mapNotNull { tree.category(it)?.name } + listOfNotNull(none.takeIf { filter.includeUncategorized })
    }
}

/** "Food", "Food, Cafes" or "Food and 5 more". */
@Composable
internal fun namesInShort(names: List<String>): String =
    if (names.size <= 2) names.joinToString() else stringResource(R.string.filter_and_more, names.first(), names.size - 1)

/** The type alone. */
@Composable
internal fun TypesPage(filter: TransactionFilter, onApply: (TransactionFilter) -> Unit, modifier: Modifier = Modifier) {
    var current by rememberSaveable(stateSaver = FilterSaver) { mutableStateOf(filter) }
    ChoicePage(
        stringResource(R.string.filter_type),
        // Only the types are from here; the saved copy of the rest has no amount and no text.
        onDone = { onApply(filter.copy(types = current.types).normalizeTypes()) },
        onReset = if (current.types.isNotEmpty()) ({ current = current.copy(types = emptySet()) }) else null,
        modifier,
    ) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Kinds.forEach { type ->
                SelectableRow(stringResource(type.kindRes()), selected = type in current.types, onClick = { current = current.toggleType(type) })
            }
        }
    }
}

/** The tags; "any" and "all at once" are asked from two of them on. */
@Composable
internal fun TagsPage(
    filter: TransactionFilter,
    tags: List<Tag>,
    usage: Map<Long, Int>,
    onFilterChange: (TransactionFilter) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val ordered = remember(tags) { orderTags(tags, usage) }
    val shown = ordered.filter { it.name.contains(query.trim(), ignoreCase = true) }
    ChoicePage(
        stringResource(R.string.filter_tags),
        onDone,
        onReset = if (filter.tagIds.isNotEmpty()) ({ onFilterChange(filter.copy(tagIds = emptySet(), tagMode = TagMatchMode.ANY)) }) else null,
        modifier,
    ) {
        val top = @Composable {
            Column {
                if (filter.tagIds.size >= 2) SegmentedPill(
                    listOf(stringResource(R.string.filter_tag_any), stringResource(R.string.filter_tag_all_at_once)),
                    if (filter.tagMode == TagMatchMode.ANY) 0 else 1,
                    onSelect = { onFilterChange(filter.copy(tagMode = if (it == 0) TagMatchMode.ANY else TagMatchMode.ALL)) },
                    Modifier.padding(bottom = FinoraSpacing.sm),
                )
                if (tags.size > FILTER_SEARCH_THRESHOLD) {
                    SearchField(query, { query = it }, stringResource(R.string.filter_tags_search), Modifier.padding(bottom = FinoraSpacing.sm))
                }
            }
        }
        val low = isLowScreen()
        if (!low) top()
        val list = rememberLazyListState()
        LazyColumn(Modifier.weight(1f, fill = false).fadesBelow { list.canScrollForward }, list) {
            if (low) item(key = "top") { top() }
            items(shown, key = { it.id }) { tag ->
                val chosen = tag.id in filter.tagIds
                val count = usage[tag.id] ?: 0
                val said = pluralStringResource(R.plurals.analytics_operations, count, count)
                SelectableRow(
                    title = tag.name,
                    selected = chosen,
                    onClick = { onFilterChange(filter.copy(tagIds = if (chosen) filter.tagIds - tag.id else filter.tagIds + tag.id)) },
                    icon = { TagBadge(color = tag.color?.let { MaterialTheme.finance.accent(it) }) },
                    value = {
                        Text(
                            count.toString(),
                            Modifier.semantics { contentDescription = said },
                            if (chosen) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    },
                )
            }
            if (shown.isEmpty()) item(key = "empty") { EmptyCard(stringResource(R.string.filter_tags_none_found), icon = AppIcons.SearchEmpty) }
        }
    }
}

/** The amount alone: "from" and "to" as large numbers. Without one [currency] in scope there is nothing to ask. */
@Composable
internal fun AmountPage(filter: TransactionFilter, currency: Currency?, onApply: (TransactionFilter) -> Unit, modifier: Modifier = Modifier) {
    var range by remember { mutableStateOf(filter.amount) }
    // Each "Reset" starts the fields anew.
    var resets by rememberSaveable { mutableIntStateOf(0) }
    ChoicePage(
        stringResource(R.string.filter_amount_short),
        onDone = { onApply(filter.copy(amount = range.takeIf { currency != null })) },
        onReset = if (range != null && currency != null) ({ range = null; resets++ }) else null,
        modifier.imePadding(),
        doneEnabled = currency != null,
    ) {
        if (currency == null) {
            Text(stringResource(R.string.filter_amount_disabled_hint), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            return@ChoicePage
        }
        key(resets) {
            val (min, max) = rememberAmountEdges(currency, range, brief = true) { range = it }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(FinoraSpacing.lg)) {
                AmountEnd(stringResource(R.string.filter_amount_from), min, currency, Modifier.weight(1f))
                FinoraVerticalDivider(height = Dimens.Sheet.AmountEnds)
                AmountEnd(stringResource(R.string.filter_amount_to), max, currency, Modifier.weight(1f))
            }
        }
    }
}

/** One end of the range. A tap anywhere on it begins the typing. */
@Composable
private fun AmountEnd(label: String, edge: AmountEdge, currency: Currency, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    val scheme = MaterialTheme.colorScheme
    Column(modifier.clickable(interactionSource = null, indication = null) { focus.requestFocus() }) {
        Text(label, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
            InlineTextField(
                edge.text,
                edge.onText,
                hint = stringResource(R.string.filter_amount_any),
                Modifier.weight(1f, fill = false).width(IntrinsicSize.Min).alignByBaseline().focusRequester(focus).semantics { contentDescription = label },
                textStyle = MaterialTheme.typography.headlineMedium,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            if (edge.text.isNotEmpty()) Text(currency.symbol, Modifier.alignByBaseline(), scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

// ---- Previews ----

private val pln = CurrencyRegistry.get("PLN")

private val previewAccounts = listOf(
    Account(1, "Main", pln, AccountType.BANK, "bank", 0xFF2563EB, null, AccountStatus.ACTIVE, 0),
    Account(2, "Cash", pln, AccountType.CASH, "cash", 0xFF16A34A, null, AccountStatus.ACTIVE, 1),
    Account(3, "Savings", pln, AccountType.SAVINGS, "savings", 0xFF9C3FE0, null, AccountStatus.ACTIVE, 2),
)

private val previewLayout = AccountLayout(balances = listOf(1L to 482_050L, 2L to 31_000L, 3L to 1_200_000L).associate { (id, minor) -> id to Balance.Value(Money(minor, pln)) })

private val previewDays = LocalDate.of(2026, 9, 1) to LocalDate.of(2026, 12, 31)

@Composable
private fun StepsPreview(dark: Boolean, step: FilterStep, filter: TransactionFilter = TransactionFilter()) = DotsSheetPreview(dark) {
    val dated = filter.copy(from = startOfDayMillis(previewDays.first), toExclusive = endExclusiveMillis(previewDays.second))
    FilterSteps(dated, previewAccounts, previewLayout, previewCategories, LocalDate.of(2024, 1, 1), {}, firstStep = step)
}

private val previewChosen = TransactionFilter(types = setOf(OperationType.EXPENSE), accountIds = setOf(1, 3), categoryIds = setOf(1, 21, 3, 41))

@Preview(widthDp = 360, heightDp = 460, name = "Filters, nothing chosen")
@Composable
private fun FilterLinesPreview() = StepsPreview(dark = true, FilterStep.LINES)

@Preview(widthDp = 360, heightDp = 460, name = "Filters, much chosen")
@Composable
private fun FilterLinesChosenPreview() = StepsPreview(dark = false, FilterStep.LINES, previewChosen)

@Preview(widthDp = 320, heightDp = 460, name = "Filters, a small phone")
@Composable
private fun FilterLinesSmallPreview() = StepsPreview(dark = true, FilterStep.LINES, previewChosen)

@Preview(widthDp = 360, heightDp = 460, name = "Filters, accounts")
@Composable
private fun FilterAccountsPreview() = StepsPreview(dark = true, FilterStep.ACCOUNTS, previewChosen)

@Preview(widthDp = 360, heightDp = 720, name = "Filters, categories")
@Composable
private fun FilterCategoriesPreview() = StepsPreview(dark = true, FilterStep.CATEGORIES, previewChosen)

@Preview(widthDp = 640, heightDp = 300, name = "Filters, period, a phone on its side")
@Composable
private fun FilterPeriodSidewaysPreview() = StepsPreview(dark = true, FilterStep.PERIOD)

@Preview(widthDp = 640, heightDp = 300, name = "Filters, categories, a phone on its side")
@Composable
private fun FilterCategoriesSidewaysPreview() = StepsPreview(dark = false, FilterStep.CATEGORIES, previewChosen)

@Preview(widthDp = 360, heightDp = 560, name = "Filters, period")
@Composable
private fun FilterPeriodPreview() = StepsPreview(dark = true, FilterStep.PERIOD)

private val previewTags = listOf(Tag(1, "vacation", 0xFF2563EB, 0), Tag(2, "work", 0xFFEA6A0C, 0), Tag(3, "family", 0xFFDB2777, 0), Tag(4, "repairs", null, 0))

@Preview(widthDp = 360, heightDp = 460, name = "Tags to filter by")
@Composable
private fun TagsPagePreview() = DotsSheetPreview(dark = true) {
    TagsPage(TransactionFilter(tagIds = setOf(1, 3)), previewTags, mapOf(1L to 24, 2L to 18, 3L to 12, 4L to 5), {}, {})
}

@Preview(widthDp = 360, heightDp = 360, name = "Types to filter by")
@Composable
private fun TypesPagePreview() = DotsSheetPreview(dark = false) { TypesPage(TransactionFilter(types = setOf(OperationType.EXPENSE)), {}) }

@Composable
private fun AmountPreview(dark: Boolean, currency: Currency?) = DotsSheetPreview(dark) {
    AmountPage(TransactionFilter(amount = AmountRange(pln, 10_000, null)), currency, {})
}

@Preview(widthDp = 360, heightDp = 260, name = "Amount to filter by")
@Composable
private fun AmountPagePreview() = AmountPreview(dark = true, pln)

@Preview(widthDp = 360, heightDp = 260, name = "Amount to filter by, several currencies")
@Composable
private fun AmountPageDisabledPreview() = AmountPreview(dark = false, null)
