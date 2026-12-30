package com.yehor.finora.ui.operations

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.catalog.DotsSheetPreview
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.input.SegmentedPill
import com.yehor.finora.designsystem.component.layout.isLowScreen
import com.yehor.finora.designsystem.component.list.PickExpander
import com.yehor.finora.designsystem.component.list.RowControl
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.list.ThreadedRow
import com.yehor.finora.designsystem.component.list.fadesBelow
import com.yehor.finora.designsystem.component.list.levelStyle
import com.yehor.finora.designsystem.component.list.threadsOf
import com.yehor.finora.designsystem.component.sheet.ChoicePage
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryNode
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.FilterScope
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.common.NoMatches

// ---- Rules (pure, so they can be unit tested) ----
//
// Every category stands for its own operations here, those without a subcategory. A parent is a sum: chosen when everything
// under it is, a dash when only a part is. The filter keeps the shortest record of it, so a parent that is chosen whole also
// takes the subcategories it gets later.

/** The categories whose own operations the filter lets through. */
internal fun TransactionFilter.chosenCategories(tree: CategoryTree): Set<Long> = FilterScope.categoryClosure(this, tree)

/** The filter that lets through the own operations of [chosen] and of nothing else. */
internal fun TransactionFilter.withChosen(chosen: Set<Long>, tree: CategoryTree): TransactionFilter {
    val ids = LinkedHashSet<Long>()
    val exact = LinkedHashSet<Long>()
    fun add(node: CategoryNode) {
        val id = node.category.id
        if (tree.stateOf(id, chosen) == ToggleableState.On) {
            ids += id
            return
        }
        if (id in chosen) {
            ids += id
            exact += id
        }
        node.children.forEach(::add)
    }
    tree.roots.forEach(::add)
    return copy(categoryIds = ids, exactCategoryIds = exact, categoryExact = false)
}

/** Of [id] with everything under it. */
internal fun CategoryTree.stateOf(id: Long, chosen: Set<Long>): ToggleableState {
    val all = descendantIds(id) + id
    return when (all.count { it in chosen }) {
        all.size -> ToggleableState.On
        0 -> ToggleableState.Off
        else -> ToggleableState.Indeterminate
    }
}

/** A tap on a category: the whole of it, or nothing of it when it was whole. */
internal fun TransactionFilter.toggleWhole(id: Long, tree: CategoryTree): TransactionFilter {
    val chosen = chosenCategories(tree)
    val all = tree.descendantIds(id) + id
    return withChosen(if (chosen.containsAll(all)) chosen - all else chosen + all, tree)
}

/** A tap on "No subcategory" of [id]: only its own operations. */
internal fun TransactionFilter.toggleOwn(id: Long, tree: CategoryTree): TransactionFilter {
    val chosen = chosenCategories(tree)
    return withChosen(if (id in chosen) chosen - id else chosen + id, tree)
}

internal fun TransactionFilter.withoutCategories(): TransactionFilter =
    copy(categoryIds = emptySet(), exactCategoryIds = emptySet(), categoryExact = false, includeUncategorized = false)

/** One row of the list. [own] is "No subcategory" of [category]; [open] is null when there is nothing to open. */
internal data class CategoryCheck(
    val category: Category,
    val level: Int,
    val state: ToggleableState,
    val own: Boolean = false,
    val open: Boolean? = null,
    /** While searching, when the tree is not shown. */
    val parentName: String? = null,
)

/** The categories of [type] with those under the [opened] ones, or a flat list of what matches [query]. */
internal fun categoryChecks(tree: CategoryTree, type: CategoryType, chosen: Set<Long>, opened: Set<Long>, query: String = ""): List<CategoryCheck> = buildList {
    val needle = query.trim()
    fun add(node: CategoryNode, level: Int, parent: String?) {
        val category = node.category
        val state = tree.stateOf(category.id, chosen)
        if (needle.isNotEmpty()) {
            if (category.name.contains(needle, ignoreCase = true)) add(CategoryCheck(category, 0, state, parentName = parent))
            node.children.forEach { add(it, 0, category.name) }
            return
        }
        val open = category.id in opened
        add(CategoryCheck(category, level, state, open = open.takeIf { node.children.isNotEmpty() }))
        if (!open || node.children.isEmpty()) return
        node.children.forEach { add(it, level + 1, category.name) }
        add(CategoryCheck(category, level + 1, ToggleableState(category.id in chosen), own = true))
    }
    tree.rootsOf(type).forEach { add(it, 0, null) }
}

/** The parents of which only a part is chosen: the list opens on them. */
internal fun TransactionFilter.partlyChosen(tree: CategoryTree): Set<Long> {
    val chosen = chosenCategories(tree)
    return chosen.flatMapTo(HashSet()) { id -> tree.ancestorsOf(id).map { it.id } + id }
        .filterTo(HashSet()) { tree.stateOf(it, chosen) == ToggleableState.Indeterminate }
}

/** Income when only that can be there, otherwise expenses. */
internal fun TransactionFilter.firstKind(tree: CategoryTree): CategoryType {
    val hasIncome = tree.rootsOf(CategoryType.INCOME).isNotEmpty()
    val onlyIncome = types == setOf(OperationType.INCOME)
    return if (tree.rootsOf(CategoryType.EXPENSE).isEmpty() || (onlyIncome && hasIncome)) CategoryType.INCOME else CategoryType.EXPENSE
}

// ---- Page ----

/** Several categories at once, like the picker of one: a tap on a name chooses, the arrow only opens. */
@Composable
internal fun CategoryChecksPage(
    filter: TransactionFilter,
    tree: CategoryTree,
    onFilterChange: (TransactionFilter) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val any = filter.categoryIds.isNotEmpty() || filter.includeUncategorized
    ChoicePage(
        stringResource(R.string.filter_categories),
        onDone,
        onReset = if (any) ({ onFilterChange(filter.withoutCategories()) }) else null,
        modifier,
        onBack,
    ) { CategoryChecks(filter, tree, onFilterChange) }
}

@Composable
private fun ColumnScope.CategoryChecks(filter: TransactionFilter, tree: CategoryTree, onFilterChange: (TransactionFilter) -> Unit) {
    var kind by rememberSaveable { mutableStateOf(filter.firstKind(tree)) }
    var query by rememberSaveable { mutableStateOf("") }
    var opened by rememberSaveable { mutableStateOf(filter.partlyChosen(tree).toList()) }
    val chosen = remember(filter, tree) { filter.chosenCategories(tree) }
    val rows = remember(tree, kind, chosen, opened, query) { categoryChecks(tree, kind, chosen, opened.toSet(), query) }
    val kinds = listOf(CategoryType.EXPENSE, CategoryType.INCOME)

    val top = @Composable {
        Column {
            if (kinds.all { tree.rootsOf(it).isNotEmpty() }) {
                SegmentedPill(
                    listOf(stringResource(R.string.filter_type_expenses), stringResource(R.string.filter_type_income)),
                    kinds.indexOf(kind),
                    onSelect = { kind = kinds[it] },
                    Modifier.padding(bottom = FinoraSpacing.md),
                )
            }
            if (tree.size > FILTER_SEARCH_THRESHOLD) {
                SearchField(query, { query = it }, stringResource(R.string.filter_categories_search), Modifier.padding(bottom = FinoraSpacing.sm))
            }
        }
    }
    val low = isLowScreen()
    if (!low) top()
    val list = rememberLazyListState()
    val threads = remember(rows) { threadsOf(rows.map { it.level }) }
    LazyColumn(Modifier.weight(1f, fill = false).fadesBelow { list.canScrollForward }, list) {
        if (low) item(key = "top") { top() }
        itemsIndexed(rows, key = { _, row -> if (row.own) "own-${row.category.id}" else row.category.id }) { index, row ->
            val id = row.category.id
            ThreadedRow(threads[index], open = row.open == true) {
                SelectableRow(
                    title = if (row.own) stringResource(R.string.filter_category_own) else row.category.name,
                    selected = row.state == ToggleableState.On,
                    onClick = { onFilterChange(if (row.own) filter.toggleOwn(id, tree) else filter.toggleWhole(id, tree)) },
                    control = RowControl.TriState(row.state),
                    icon = if (row.level == 0) ({ IconBadge(row.category.icon, row.category.color, ColorPalette.defaultFor(row.category.type)) }) else null,
                    subtitle = row.parentName,
                    titleStyle = levelStyle(row.level),
                    end = { PickExpander(row.open) { opened = if (id in opened) opened - id else opened + id } },
                )
            }
        }
        if (rows.isEmpty()) item(key = "empty") { NoMatches() }
        // It has no kind and always comes last.
        if (query.isBlank()) item(key = "uncategorized") {
            SelectableRow(
                title = stringResource(R.string.picker_uncategorized),
                selected = filter.includeUncategorized,
                onClick = { onFilterChange(filter.copy(includeUncategorized = !filter.includeUncategorized)) },
                icon = { UncategorizedIcon() },
                end = { PickExpander(null) {} },
            )
        }
    }
}

// ---- Previews ----

internal val previewCategories: List<Category> = listOf(
    Category(1, "Groceries", "groceries", 0xFF16A34A, CategoryType.EXPENSE, null, 0),
    Category(11, "Market", null, null, CategoryType.EXPENSE, 1, 0),
    Category(2, "Cafes", "restaurant", 0xFFEA6A0C, CategoryType.EXPENSE, null, 1),
    Category(21, "Lunches", null, null, CategoryType.EXPENSE, 2, 0),
    Category(22, "Delivery", null, null, CategoryType.EXPENSE, 2, 1),
    Category(3, "Transport", "bus", 0xFF2563EB, CategoryType.EXPENSE, null, 2),
    Category(4, "Home", "home", 0xFF9C3FE0, CategoryType.EXPENSE, null, 3),
    Category(41, "Repairs", null, null, CategoryType.EXPENSE, 4, 0),
    Category(411, "Tools", null, null, CategoryType.EXPENSE, 41, 0),
    Category(412, "Paint", null, null, CategoryType.EXPENSE, 41, 1),
    Category(5, "Salary", "bank", 0xFF16A34A, CategoryType.INCOME, null, 0),
)

@Composable
private fun ChecksPreview(dark: Boolean, filter: TransactionFilter) = DotsSheetPreview(dark) {
    var shown by remember { mutableStateOf(filter) }
    CategoryChecksPage(shown, remember { CategoryTree(previewCategories) }, { shown = it }, {})
}

@Preview(widthDp = 360, heightDp = 720, name = "Several categories, a part of one")
@Composable
private fun CategoryChecksPartPreview() = ChecksPreview(dark = true, TransactionFilter(categoryIds = setOf(1, 21)))

@Preview(widthDp = 360, heightDp = 720, name = "Several categories, the third level")
@Composable
private fun CategoryChecksThirdLevelPreview() = ChecksPreview(dark = false, TransactionFilter(categoryIds = setOf(412), includeUncategorized = true))

@Preview(widthDp = 320, heightDp = 480, name = "Several categories, none, a small phone")
@Composable
private fun CategoryChecksSmallPreview() = ChecksPreview(dark = true, TransactionFilter())
