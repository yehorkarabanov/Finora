package com.yehor.finora.ui.operations

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.KeyboardType
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.FinoraTextField
import com.yehor.finora.designsystem.component.layout.PillFlow
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.RowControl
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.hasDots
import com.yehor.finora.designsystem.theme.pageGap
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryNode
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.AmountParseResult
import com.yehor.finora.domain.money.AmountParser
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.AmountRange
import com.yehor.finora.domain.operation.FilterScope
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.tag.Tag
import com.yehor.finora.ui.common.AccountChecklist
import com.yehor.finora.ui.common.AccountSelection
import com.yehor.finora.ui.common.CategoryLevelIndent
import com.yehor.finora.ui.common.TagFilterPicker
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal fun startOfDayMillis(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long =
    date.atStartOfDay(zone).toInstant().toEpochMilli()

/** The end day is inclusive, so the stored bound is the start of the next local day. */
internal fun endExclusiveMillis(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long =
    startOfDayMillis(date.plusDays(1), zone)

internal fun dateOf(millis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

/** The parts of the filter sheet a caller can show. */
enum class FilterSection { TYPE, ACCOUNT, CATEGORY, TAG, DATE, AMOUNT, TEXT }

/** All three types selected is the same as no type filter. */
internal fun TransactionFilter.normalizeTypes(): TransactionFilter =
    if (types.containsAll(listOf(OperationType.INCOME, OperationType.EXPENSE, OperationType.TRANSFER))) copy(types = emptySet()) else this

/** Clears only the dimensions the sheet shows, so a one-section sheet never wipes the other filters. */
internal fun TransactionFilter.resetSections(sections: Set<FilterSection>): TransactionFilter {
    val default = TransactionFilter()
    return copy(
        types = if (FilterSection.TYPE in sections) default.types else types,
        accountIds = if (FilterSection.ACCOUNT in sections) default.accountIds else accountIds,
        categoryIds = if (FilterSection.CATEGORY in sections) default.categoryIds else categoryIds,
        exactCategoryIds = if (FilterSection.CATEGORY in sections) default.exactCategoryIds else exactCategoryIds,
        categoryExact = if (FilterSection.CATEGORY in sections) default.categoryExact else categoryExact,
        includeUncategorized = if (FilterSection.CATEGORY in sections) default.includeUncategorized else includeUncategorized,
        tagIds = if (FilterSection.TAG in sections) default.tagIds else tagIds,
        tagMode = if (FilterSection.TAG in sections) default.tagMode else tagMode,
        from = if (FilterSection.DATE in sections) default.from else from,
        toExclusive = if (FilterSection.DATE in sections) default.toExclusive else toExclusive,
        amount = if (FilterSection.AMOUNT in sections) default.amount else amount,
    )
}

private fun FilterSection.titleRes(): Int = when (this) {
    FilterSection.TYPE -> R.string.filter_type
    FilterSection.ACCOUNT -> R.string.filter_accounts
    FilterSection.CATEGORY -> R.string.filter_categories
    FilterSection.TAG -> R.string.filter_tags
    FilterSection.DATE -> R.string.filter_date
    FilterSection.AMOUNT -> R.string.filter_amount
    FilterSection.TEXT -> R.string.filter_title
}

internal fun OperationType.kindRes(): Int = when (this) {
    OperationType.INCOME -> R.string.transaction_kind_income
    OperationType.TRANSFER -> R.string.transaction_kind_transfer
    else -> R.string.transaction_kind_expense
}

/** In a look with dots the types, the accounts, the categories and the period are the only [sections] shown together. */
@Composable
fun TransactionFilterSheet(
    filter: TransactionFilter,
    accounts: List<Account>,
    accountLayout: AccountLayout,
    categories: List<Category>,
    tags: List<Tag>,
    earliest: LocalDate?,
    onApply: (TransactionFilter) -> Unit,
    onDismiss: () -> Unit,
    sections: Set<FilterSection> = FilterSection.entries.toSet(),
) {
    if (hasDots()) {
        val apply = { chosen: TransactionFilter -> onApply(chosen); onDismiss() }
        FinoraSheet(onDismiss) {
            when (sections.singleOrNull()) {
                FilterSection.TYPE -> TypesPage(filter, apply)
                FilterSection.AMOUNT -> AmountPage(filter, FilterScope.scopeCurrency(filter, accounts), apply)
                else -> FilterSteps(filter, accounts, accountLayout, categories, earliest, apply)
            }
        }
        return
    }
    var current by remember { mutableStateOf(filter) }
    val scopeCurrency = FilterScope.scopeCurrency(current, accounts)
    var showDateSheet by rememberSaveable { mutableStateOf(false) }

    FinoraSheet(onDismiss) {
        val single = sections.singleOrNull()
        // The header names the only section; several have a title each.
        val titled = single == null
        SheetHeader(stringResource(single?.titleRes() ?: R.string.filter_title))
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(bottom = FinoraSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(pageGap),
        ) {
            if (FilterSection.TYPE in sections) {
                FilterGroup(stringResource(R.string.filter_type).takeIf { titled }) {
                    PillFlow {
                        listOf(OperationType.EXPENSE, OperationType.INCOME, OperationType.TRANSFER).forEach { type ->
                            val selected = type in current.types
                            FilterPill(
                                label = stringResource(type.kindRes()),
                                active = selected,
                                onClick = {
                                    current = current.copy(types = if (selected) current.types - type else current.types + type)
                                },
                            )
                        }
                    }
                }
            }

            if (FilterSection.ACCOUNT in sections) {
                FilterGroup(stringResource(R.string.filter_accounts).takeIf { titled }) {
                    val accountUniverse = accounts.map { it.id }
                    GroupedCard(Modifier.fillMaxWidth()) {
                        AccountChecklist(
                            accounts = accounts,
                            layout = accountLayout,
                            excluded = AccountSelection.fromFilterIds(current.accountIds, accountUniverse),
                            onChange = { current = current.copy(accountIds = AccountSelection.toFilterIds(it, accountUniverse)) },
                        )
                    }
                }
            }

            if (FilterSection.CATEGORY in sections) {
                CategoryFilter(
                    categories = categories,
                    selectedIds = current.categoryIds,
                    exactIds = current.exactCategoryIds,
                    isGlobalExact = current.categoryExact,
                    includeUncategorized = current.includeUncategorized,
                    onCycleCategory = { id, hasChildren ->
                        val isSelected = id in current.categoryIds
                        val isExact = isSelected && (id in current.exactCategoryIds || current.categoryExact)
                        current = if (!hasChildren) {
                            if (isSelected) {
                                current.copy(
                                    categoryIds = current.categoryIds - id,
                                    exactCategoryIds = current.exactCategoryIds - id,
                                )
                            } else {
                                current.copy(
                                    categoryIds = current.categoryIds + id,
                                    exactCategoryIds = current.exactCategoryIds - id,
                                )
                            }
                        } else {
                            when {
                                !isSelected -> {
                                    // Stage 1: Select direct only
                                    current.copy(
                                        categoryIds = current.categoryIds + id,
                                        exactCategoryIds = current.exactCategoryIds + id,
                                    )
                                }
                                isExact -> {
                                    // Stage 2: Select direct and all descendants
                                    current.copy(
                                        categoryIds = current.categoryIds,
                                        exactCategoryIds = current.exactCategoryIds - id,
                                        categoryExact = false,
                                    )
                                }
                                else -> {
                                    // Stage 3: Deselect all
                                    current.copy(
                                        categoryIds = current.categoryIds - id,
                                        exactCategoryIds = current.exactCategoryIds - id,
                                    )
                                }
                            }
                        }
                    },
                    onToggleUncategorized = { current = current.copy(includeUncategorized = !current.includeUncategorized) },
                    initiallyExpanded = single == FilterSection.CATEGORY,
                )
            }

            if (FilterSection.TAG in sections) {
                FilterGroup(stringResource(R.string.filter_tags).takeIf { titled }) {
                    if (tags.isEmpty()) {
                        EmptyCard(stringResource(R.string.tags_empty_title), icon = AppIcons.Tag)
                    } else {
                        TagFilterPicker(
                            allTags = tags,
                            selectedTagIds = current.tagIds,
                            tagMode = current.tagMode,
                            onToggleTag = { id ->
                                current = current.copy(
                                    tagIds = if (id in current.tagIds) current.tagIds - id else current.tagIds + id,
                                )
                            },
                            onModeChange = { current = current.copy(tagMode = it) },
                        )
                    }
                }
            }

            if (FilterSection.DATE in sections) {
                FilterGroup(stringResource(R.string.filter_date).takeIf { titled }) {
                    GroupedCard(Modifier.fillMaxWidth()) {
                        ListRow(
                            icon = { RoundIcon(AppIcons.Calendar, MaterialTheme.colorScheme.primary) },
                            title = stringResource(R.string.filter_period),
                            subtitle = dateLabel(current) ?: stringResource(R.string.filter_date_any),
                            trailing = { Icon(AppIcons.Next, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                            onClick = { showDateSheet = true },
                        )
                    }
                    if (current.from != null || current.toExclusive != null) {
                        TextAction(
                            stringResource(R.string.filter_clear_date),
                            onClick = { current = current.copy(from = null, toExclusive = null) },
                        )
                    }
                }
            }

            if (FilterSection.AMOUNT in sections) {
                FilterGroup(stringResource(R.string.filter_amount).takeIf { titled }) {
                    if (scopeCurrency != null) {
                        AmountRangeFields(
                            currency = scopeCurrency,
                            range = current.amount,
                            onChange = { current = current.copy(amount = it) },
                        )
                    } else {
                        Text(
                            stringResource(R.string.filter_amount_disabled_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = FinoraSpacing.sm, bottom = FinoraSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextAction(stringResource(R.string.filter_reset), onClick = { current = current.resetSections(sections) })
            PrimaryButton(
                text = stringResource(R.string.filter_apply),
                onClick = {
                    // An amount range only means something while one currency is in scope.
                    onApply((if (scopeCurrency == null) current.copy(amount = null) else current).normalizeTypes())
                    onDismiss()
                },
                modifier = Modifier.weight(1f),
                // An amount-only sheet has nothing to apply without a single currency in scope.
                enabled = !(sections == setOf(FilterSection.AMOUNT) && scopeCurrency == null),
            )
        }
    }

    if (showDateSheet) {
        DateFilterSheet(
            filter = current,
            earliest = earliest,
            onApply = { from, toExclusive -> current = current.copy(from = from, toExclusive = toExclusive) },
            onDismiss = { showDateSheet = false },
        )
    }
}

/** One dimension of the sheet under its [title]; null while the sheet's header is the title. */
@Composable
private fun FilterGroup(title: String?, content: @Composable ColumnScope.() -> Unit) {
    if (title != null) TitledSection(title, content = content) else Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm), content = content)
}

/** The empty decimals of a whole amount. */
private val WholeAmount = Regex("\\.0+$")

/** The text of one end of an [AmountRange]. */
internal class AmountEdge(val text: String, val onText: (String) -> Unit)

/** The lower and the upper end as they are typed; [onChange] gets the range that they make. In [brief] "100.00" begins as "100". */
@Composable
internal fun rememberAmountEdges(currency: Currency, range: AmountRange?, brief: Boolean = false, onChange: (AmountRange?) -> Unit): Pair<AmountEdge, AmountEdge> {
    fun text(minor: Long?) = minor?.let { Money(it, currency).toPlainString() }.orEmpty().let { if (brief) it.replace(WholeAmount, "") else it }
    var minText by remember(currency) { mutableStateOf(text(range?.minMinor)) }
    var maxText by remember(currency) { mutableStateOf(text(range?.maxMinor)) }

    fun parse(value: String): Long? = (AmountParser.parse(value, currency) as? AmountParseResult.Value)?.minor

    fun publish(min: String, max: String) {
        val minMinor = parse(min)
        val maxMinor = parse(max)
        onChange(if (minMinor == null && maxMinor == null) null else AmountRange(currency, minMinor, maxMinor))
    }
    return AmountEdge(minText) { minText = it; publish(it, maxText) } to AmountEdge(maxText) { maxText = it; publish(minText, it) }
}

@Composable
private fun AmountRangeFields(
    currency: Currency,
    range: AmountRange?,
    onChange: (AmountRange?) -> Unit,
) {
    val (min, max) = rememberAmountEdges(currency, range, onChange = onChange)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.lg)) {
        FinoraTextField(
            value = min.text,
            onValueChange = min.onText,
            label = "${stringResource(R.string.filter_amount_min)} (${currency.symbol})",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
        )
        FinoraTextField(
            value = max.text,
            onValueChange = max.onText,
            label = "${stringResource(R.string.filter_amount_max)} (${currency.symbol})",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun CategoryFilter(
    categories: List<Category>,
    selectedIds: Set<Long>,
    exactIds: Set<Long>,
    isGlobalExact: Boolean,
    includeUncategorized: Boolean,
    onCycleCategory: (id: Long, hasChildren: Boolean) -> Unit,
    onToggleUncategorized: () -> Unit,
    initiallyExpanded: Boolean = false,
) {
    val totalCount = selectedIds.size + if (includeUncategorized) 1 else 0
    var expanded by remember { mutableStateOf(initiallyExpanded || totalCount > 0) }
    val tree = remember(categories) { CategoryTree(categories) }

    TitledSection(
        if (totalCount > 0) stringResource(R.string.filter_categories_count, totalCount) else stringResource(R.string.filter_categories),
        actionLabel = stringResource(if (expanded) R.string.action_collapse else R.string.action_expand),
        onAction = { expanded = !expanded },
    ) {
        if (expanded) GroupedCard(Modifier.fillMaxWidth()) {
            listOf(CategoryType.EXPENSE, CategoryType.INCOME).forEach { type ->
                tree.rootsOf(type).forEach { node ->
                    CategoryCheckRow(
                        node = node,
                        level = 0,
                        selectedIds = selectedIds,
                        exactIds = exactIds,
                        isGlobalExact = isGlobalExact,
                        onCycleCategory = onCycleCategory,
                    )
                }
            }
            SelectableRow(
                title = stringResource(R.string.picker_uncategorized),
                selected = includeUncategorized,
                onClick = onToggleUncategorized,
            )
        }
    }
}

@Composable
private fun CategoryCheckRow(
    node: CategoryNode,
    level: Int,
    selectedIds: Set<Long>,
    exactIds: Set<Long>,
    isGlobalExact: Boolean,
    onCycleCategory: (id: Long, hasChildren: Boolean) -> Unit,
) {
    val id = node.category.id
    val hasChildren = node.children.isNotEmpty()
    val isSelected = id in selectedIds
    val isExact = isSelected && (isGlobalExact || id in exactIds)

    val checkboxState = when {
        !isSelected -> ToggleableState.Off
        hasChildren && isExact -> ToggleableState.Indeterminate
        else -> ToggleableState.On
    }

    val supportingText = if (hasChildren && isSelected) {
        if (isExact) stringResource(R.string.filter_category_stage_direct)
        else stringResource(R.string.filter_category_stage_recursive)
    } else null

    SelectableRow(
        title = node.category.name,
        selected = isSelected,
        onClick = { onCycleCategory(id, hasChildren) },
        modifier = Modifier.padding(start = CategoryLevelIndent * level),
        control = if (hasChildren) RowControl.TriState(checkboxState) else RowControl.Check,
        subtitle = supportingText,
    )
    node.children.forEach {
        CategoryCheckRow(
            node = it,
            level = level + 1,
            selectedIds = selectedIds,
            exactIds = exactIds,
            isGlobalExact = isGlobalExact,
            onCycleCategory = onCycleCategory,
        )
    }
}
