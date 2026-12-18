package com.yehor.finora.ui.operations

import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.list.sliceShape
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryNode
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.input.SegmentedPill
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.IconBadge


// ---- Selection rules (pure, so they can be unit tested) ----

/** Turns the global "all exact" flag into per-category flags, so single categories can be edited. */
internal fun TransactionFilter.withPerCategoryExact(): TransactionFilter =
    if (!categoryExact) this else copy(exactCategoryIds = categoryIds, categoryExact = false)

/**
 * Selecting a category includes its subcategories, and drops descendants that were picked one by one
 * (they are now covered). Selecting it again removes it.
 */
internal fun TransactionFilter.toggleCategory(id: Long, tree: CategoryTree): TransactionFilter {
    val f = withPerCategoryExact()
    return if (id in f.categoryIds) {
        f.copy(categoryIds = f.categoryIds - id, exactCategoryIds = f.exactCategoryIds - id)
    } else {
        val descendants = tree.descendantIds(id)
        f.copy(categoryIds = f.categoryIds - descendants + id, exactCategoryIds = f.exactCategoryIds - descendants - id)
    }
}

/** Switches a selected parent between "with subcategories" and "direct only". */
internal fun TransactionFilter.toggleDirectOnly(id: Long): TransactionFilter {
    val f = withPerCategoryExact()
    if (id !in f.categoryIds) return f
    return f.copy(exactCategoryIds = if (id in f.exactCategoryIds) f.exactCategoryIds - id else f.exactCategoryIds + id)
}

/** Categories that are implicitly included because an ancestor is selected with its subcategories. */
internal fun TransactionFilter.coveredCategoryIds(tree: CategoryTree): Set<Long> =
    categoryIds
        .filter { !categoryExact && it !in exactCategoryIds }
        .flatMapTo(HashSet()) { tree.descendantIds(it) }

// ---- Sheet ----

/**
 * Category filter in the design-system style: Expense / Income tabs, one connected group of rows with
 * category badges, expandable parents, and changes applied immediately (like the account sheet).
 */
@Composable
fun CategoryFilterSheet(
    filter: TransactionFilter,
    categories: List<Category>,
    onFilterChange: (TransactionFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    val tree = remember(categories) { CategoryTree(categories) }
    val hasIncome = tree.rootsOf(CategoryType.INCOME).isNotEmpty()
    val hasExpense = tree.rootsOf(CategoryType.EXPENSE).isNotEmpty()
    var tab by rememberSaveable {
        mutableStateOf(
            if (!hasExpense || (filter.types == setOf(OperationType.INCOME) && hasIncome)) CategoryType.INCOME else CategoryType.EXPENSE,
        )
    }
    var query by rememberSaveable { mutableStateOf("") }
    // Parents open when something under them is selected.
    val expanded = remember {
        mutableStateListOf<Long>().apply {
            filter.categoryIds.forEach { id -> tree.ancestorsOf(id).forEach { if (it.id !in this) add(it.id) } }
        }
    }
    val covered = filter.coveredCategoryIds(tree)
    val selectedCount = filter.categoryIds.size + if (filter.includeUncategorized) 1 else 0

    FinoraSheet(onDismiss) {
        Column {
            SheetHeader(title = stringResource(R.string.filter_categories))

            if (hasExpense && hasIncome) {
                KindTabs(
                    selected = tab,
                    expenseCount = filter.categoryIds.count { tree.category(it)?.type == CategoryType.EXPENSE },
                    incomeCount = filter.categoryIds.count { tree.category(it)?.type == CategoryType.INCOME },
                    onSelect = { tab = it },
                    modifier = Modifier.padding(vertical = FinoraSpacing.xs),
                )
            }
            if (categories.size > FILTER_SEARCH_THRESHOLD) {
                SearchField(
                    query,
                    { query = it },
                    stringResource(R.string.filter_categories_search),
                    Modifier.padding(vertical = FinoraSpacing.sm),
                )
            }

            val rows = remember(tree, tab, query, expanded.toList()) { visibleRows(tree, tab, query, expanded) }
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                contentPadding = PaddingValues(top = FinoraSpacing.sm, bottom = FinoraSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
            ) {
                rows.forEachIndexed { index, row ->
                    item(key = row.node.category.id) {
                        val id = row.node.category.id
                        val isSelected = id in filter.categoryIds
                        CategoryTreeRow(
                            row = row,
                            shape = sliceShape(index, rows.size),
                            selected = isSelected,
                            coveredBy = if (id in covered) {
                                tree.ancestorsOf(id)
                                    .firstOrNull { it.id in filter.categoryIds && !filter.categoryExact && it.id !in filter.exactCategoryIds }
                                    ?.name
                            } else {
                                null
                            },
                            directOnly = isSelected && (filter.categoryExact || id in filter.exactCategoryIds),
                            expanded = id in expanded,
                            onToggle = { onFilterChange(filter.toggleCategory(id, tree)) },
                            onToggleDirectOnly = { onFilterChange(filter.toggleDirectOnly(id)) },
                            onToggleExpanded = { if (id in expanded) expanded.remove(id) else expanded.add(id) },
                        )
                    }
                }
                if (rows.isEmpty()) {
                    item(key = "empty") {
                        EmptyCard(stringResource(R.string.filter_categories_none_found), icon = AppIcons.SearchEmpty)
                    }
                }
                // Uncategorized is not tied to a type and always comes last.
                if (query.isBlank()) {
                    item(key = "gap") { Box(Modifier.height(10.dp)) }
                    item(key = "uncategorized") {
                        UncategorizedRow(
                            checked = filter.includeUncategorized,
                            onToggle = { onFilterChange(filter.copy(includeUncategorized = !filter.includeUncategorized)) },
                        )
                    }
                }
            }
            FilterSheetFooter(
                onReset = {
                    onFilterChange(
                        filter.copy(
                            categoryIds = emptySet(),
                            exactCategoryIds = emptySet(),
                            categoryExact = false,
                            includeUncategorized = false,
                        ),
                    )
                },
                resetEnabled = selectedCount > 0,
                onDone = onDismiss,
            )
        }
    }
}

private data class VisibleRow(val node: CategoryNode, val depth: Int, val parentName: String?)

/** The tree flattened to what is on screen. A search shows matches flat, with the parent name. */
private fun visibleRows(tree: CategoryTree, type: CategoryType, query: String, expanded: List<Long>): List<VisibleRow> {
    val result = mutableListOf<VisibleRow>()
    val needle = query.trim()
    fun walk(node: CategoryNode, depth: Int, parent: String?) {
        if (needle.isEmpty()) {
            result += VisibleRow(node, depth, null)
            if (node.category.id in expanded) node.children.forEach { walk(it, depth + 1, node.category.name) }
        } else {
            if (node.category.name.contains(needle, ignoreCase = true)) result += VisibleRow(node, 0, parent)
            node.children.forEach { walk(it, depth + 1, node.category.name) }
        }
    }
    tree.rootsOf(type).forEach { walk(it, 0, null) }
    return result
}

@Composable
private fun KindTabs(
    selected: CategoryType,
    expenseCount: Int,
    incomeCount: Int,
    onSelect: (CategoryType) -> Unit,
    modifier: Modifier = Modifier,
) {
    fun label(text: String, count: Int) = if (count > 0) "$text · $count" else text
    SegmentedPill(
        options = listOf(
            label(stringResource(R.string.filter_type_expenses), expenseCount),
            label(stringResource(R.string.filter_type_income), incomeCount),
        ),
        selected = if (selected == CategoryType.EXPENSE) 0 else 1,
        onSelect = { onSelect(if (it == 0) CategoryType.EXPENSE else CategoryType.INCOME) },
        modifier = modifier,
    )
}

@Composable
private fun UncategorizedRow(checked: Boolean, onToggle: () -> Unit) {
    Surface(shape = FinoraShape.xl, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        SelectableRow(
            title = stringResource(R.string.picker_uncategorized),
            selected = checked,
            onClick = onToggle,
            controlAtStart = true,
            icon = {
                RoundIcon(
                    AppIcons.Help,
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    size = 36.dp,
                    container = MaterialTheme.colorScheme.surfaceContainer,
                )
            },
        )
    }
}

/**
 * One category in the tree: a checkbox row at full contrast, indented by depth with a hairline lead
 * line, then the expand button and the scope pill beside it. A category covered by a selected parent
 * (named by [coveredBy]) is checked and locked; a tap tells why.
 */
@Composable
private fun CategoryTreeRow(
    row: VisibleRow,
    shape: Shape,
    selected: Boolean,
    coveredBy: String?,
    directOnly: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onToggleDirectOnly: () -> Unit,
    onToggleExpanded: () -> Unit,
) {
    val category = row.node.category
    val childCount = row.node.children.size
    val hasChildren = childCount > 0
    val parentName = row.parentName
    Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            if (row.depth > 0) {
                Box(Modifier.width(16.dp * row.depth).fillMaxHeight()) {
                    Box(
                        Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(hairline(MaterialTheme.finance.isDark).brush),
                    )
                }
            }
            Column(Modifier.weight(1f)) {
            SelectableRow(
                title = category.name,
                selected = selected || coveredBy != null,
                onClick = onToggle,
                controlAtStart = true,
                icon = {
                    IconBadge(
                        icon = category.icon,
                        color = category.color,
                        fallbackColor = ColorPalette.defaultFor(category.type),
                        size = 36,
                    )
                },
                subtitle = when {
                    parentName != null -> parentName
                    hasChildren -> pluralStringResource(R.plurals.filter_subcategories_count, childCount, childCount)
                    else -> null
                },
                locked = coveredBy != null,
                disabledReason = coveredBy?.let { stringResource(R.string.filter_category_covered, it) },
            )
            // Under the name, aligned with it (row padding + 24dp checkbox + gap + badge), so long names keep the width.
            if (hasChildren && selected && parentName == null) {
                ScopePill(
                    directOnly = directOnly,
                    onClick = onToggleDirectOnly,
                    modifier = Modifier.padding(start = ListRowIconInset + 24.dp + FinoraSpacing.md, bottom = FinoraSpacing.md),
                )
            }
            }
            if (hasChildren && parentName == null) {
                RoundIconButton(
                    if (expanded) AppIcons.Collapse else AppIcons.Expand,
                    stringResource(if (expanded) R.string.filter_categories_collapse else R.string.filter_categories_expand),
                    onToggleExpanded,
                    modifier = Modifier.padding(end = FinoraSpacing.sm),
                )
            } else {
                Box(Modifier.width(12.dp))
            }
        }
    }
}

/** "With subcategories ▾" / "Direct only ▾": one tap flips how a selected parent matches. */
@Composable
private fun ScopePill(directOnly: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = PillShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier.height(28.dp),
    ) {
        Row(Modifier.padding(start = FinoraSpacing.md, end = FinoraSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (directOnly) R.string.filter_category_stage_direct else R.string.filter_category_stage_recursive),
                style = MaterialTheme.typography.labelMedium,
            )
            Icon(AppIcons.Expand, contentDescription = null, modifier = Modifier.size(IconSize.Small))
        }
    }
}
