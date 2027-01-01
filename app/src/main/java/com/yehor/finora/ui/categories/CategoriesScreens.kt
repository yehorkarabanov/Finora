package com.yehor.finora.ui.categories

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.data.repo.DeletionImpact
import com.yehor.finora.data.repo.ReassignTarget
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.dialog.DialogSurface
import com.yehor.finora.designsystem.component.dialog.FinoraAlert
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.display.EmptyState
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.input.SegmentedPill
import com.yehor.finora.designsystem.component.layout.PageScaffold
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.PartingCard
import com.yehor.finora.designsystem.component.list.ReorderDragArea
import com.yehor.finora.designsystem.component.list.ReorderHandle
import com.yehor.finora.designsystem.component.list.ReorderableColumn
import com.yehor.finora.designsystem.component.list.RowControl
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.list.ThreadedRow
import com.yehor.finora.designsystem.component.list.threadsOf
import com.yehor.finora.designsystem.component.menu.MenuAction
import com.yehor.finora.designsystem.component.menu.MoreMenuButton
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.pageGap
import com.yehor.finora.designsystem.theme.pageMargin
import com.yehor.finora.designsystem.theme.widgets
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryNode
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.category.SiblingGroup
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.ui.common.CategoryPickerModel
import com.yehor.finora.ui.common.CategoryTreePicker
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.common.PickerMode
import com.yehor.finora.ui.common.PickerRow
import com.yehor.finora.ui.common.rememberSearchOpener
import com.yehor.finora.ui.guide.PageGuide
import com.yehor.finora.ui.navigation.shellBottomPadding

private val TabOrder = listOf(CategoryType.EXPENSE, CategoryType.INCOME, CategoryType.TRANSFER)

@StringRes
internal fun CategoryType.labelRes(): Int = when (this) {
    CategoryType.EXPENSE -> R.string.categories_tab_expense
    CategoryType.INCOME -> R.string.categories_tab_income
    CategoryType.TRANSFER -> R.string.categories_tab_transfer
}

@Composable
internal fun CategoryType.kindColor(): Color = when (this) {
    CategoryType.EXPENSE -> MaterialTheme.finance.expense
    CategoryType.INCOME -> MaterialTheme.finance.income
    CategoryType.TRANSFER -> MaterialTheme.colorScheme.primary
}

@Composable
fun CategoriesScreen(
    onBack: () -> Unit,
    onAdd: (type: CategoryType, parentId: Long?) -> Unit,
    onEdit: (Long) -> Unit,
    onReviewTransactions: (Long) -> Unit,
    viewModel: CategoriesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Where an open category is a card of its own, there is one at a time. While the order is changed, any number.
    val oneOpen = MaterialTheme.widgets && !state.reordering
    var pickOther by rememberSaveable { mutableStateOf(false) }

    CategoriesContent(
        state = state,
        onBack = onBack,
        onType = viewModel::onType,
        onToggle = { viewModel.toggle(it, alone = oneOpen) },
        onAdd = onAdd,
        onEdit = onEdit,
        onDelete = viewModel::requestDelete,
        onStartReorder = viewModel::startReorder,
        onMove = viewModel::moveCategory,
        onFinishReorder = viewModel::finishReorder,
    )

    state.delete?.let { dialog ->
        DeleteCategoryDialog(
            state = dialog,
            onUncategorized = { viewModel.onTarget(ReassignTarget.Uncategorized) },
            onSuggested = { dialog.impact.suggestedTarget?.let { viewModel.onTarget(ReassignTarget.To(it)) } },
            onChooseOther = { pickOther = true },
            onReviewTransactions = {
                viewModel.dismissDelete()
                onReviewTransactions(dialog.categoryId)
            },
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::dismissDelete,
        )
        if (pickOther) {
            FinoraSheet(onDismiss = { pickOther = false }) {
                CategoryTreePicker(
                    type = dialog.type,
                    mode = PickerMode.Assign(excludedId = dialog.categoryId),
                    onSelect = { id ->
                        id?.let { viewModel.onTarget(ReassignTarget.To(it)) }
                        pickOther = false
                    },
                    modifier = Modifier.padding(bottom = FinoraSpacing.lg),
                )
            }
        }
    }
}

@Composable
internal fun CategoriesContent(
    state: CategoriesUiState,
    onBack: () -> Unit,
    onType: (CategoryType) -> Unit,
    onToggle: (Long) -> Unit,
    onAdd: (CategoryType, Long?) -> Unit,
    onEdit: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onStartReorder: () -> Unit = {},
    onMove: (SiblingGroup, Int, Int) -> Unit = { _, _, _ -> },
    onFinishReorder: () -> Unit = {},
    /** What is in the search to begin with. */
    searchFor: String = "",
) {
    var query by rememberSaveable { mutableStateOf(searchFor) }
    val search = rememberSearchOpener(isEmpty = query.isEmpty())
    val searching = query.isNotBlank() && !state.reordering
    val found = remember(state.tree, state.type, query) { if (query.isBlank()) emptyList() else CategoryListLogic.found(state.tree, state.type, query) }
    // In a look with widgets the search is one more button until it is needed.
    val searchButton = MaterialTheme.widgets
    val searchShown = !state.reordering && (!searchButton || search.open || query.isNotEmpty())
    // The whole tree, collapsed subtrees included, so a parent's children expand and collapse in place.
    val fullRows = remember(state.tree, state.type, state.expanded) {
        CategoryListLogic.fullRows(state.tree, state.type, state.expanded)
    }
    val shown = remember(fullRows, state.expanded) { CategoryListLogic.shownIds(fullRows, state.expanded) }
    val groups = remember(fullRows) { CategoryListLogic.groups(fullRows) }
    val reduceMotion = rememberReduceMotion()
    val listState = rememberLazyListState()
    val place = remember(listState) { ListPlace(listState) }
    LaunchedEffect(searching) { if (searching) listState.requestScrollToItem(0) }

    // The order is written once: on Done, on back, or when the screen leaves (a no-op outside the mode).
    val finishReorder by rememberUpdatedState(onFinishReorder)
    BackHandler(enabled = state.reordering) { finishReorder() }
    DisposableEffect(Unit) { onDispose { finishReorder() } }

    PageScaffold(
        topBar = {
            Column {
                // In the mode the back arrow ends it and stays, like system back (BackHandler above).
                TopBar(stringResource(R.string.categories_title), if (state.reordering) onFinishReorder else onBack, wholeTitle = true) {
                    if (state.reordering) {
                        TextAction(stringResource(R.string.selector_done), onFinishReorder)
                    } else {
                        if (searchButton) {
                            RoundIconButton(
                                AppIcons.Search,
                                stringResource(if (searchShown) R.string.transactions_search_hide else R.string.filter_categories_search),
                                onClick = {
                                    if (searchShown) {
                                        search.open = false
                                        query = ""
                                    } else {
                                        search.show()
                                    }
                                },
                            )
                        }
                        if (state.canReorder) {
                            RoundIconButton(AppIcons.Reorder, stringResource(R.string.categories_reorder), onStartReorder)
                        }
                        RoundIconButton(AppIcons.Add, stringResource(R.string.categories_add), { onAdd(state.type, null) })
                    }
                }
                if (!state.reordering) PageGuide()
                AnimatedVisibility(searchShown, enter = FinoraMotion.expandIn(reduceMotion), exit = FinoraMotion.collapseOut(reduceMotion)) {
                    SearchField(
                        query = query,
                        onQueryChange = {
                            // Emptying the field does not take it away.
                            search.open = true
                            query = it
                        },
                        placeholder = stringResource(R.string.filter_categories_search),
                        modifier = Modifier.padding(horizontal = pageMargin, vertical = FinoraSpacing.xs).focusRequester(search.focus),
                    )
                }
            }
        },
    ) { padding ->
        val inWidgets = MaterialTheme.widgets
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .onPlaced { place.coordinates = it },
            state = listState,
            userScrollEnabled = searching || !(inWidgets && groups.isEmpty()),
            contentPadding = PaddingValues(start = pageMargin, end = pageMargin, top = FinoraSpacing.sm, bottom = shellBottomPadding + FinoraSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(pageGap),
        ) {
            item(key = "tabs") {
                SegmentedPill(
                    options = TabOrder.map { stringResource(it.labelRes()) },
                    selected = TabOrder.indexOf(state.type),
                    onSelect = { onType(TabOrder[it]) },
                )
            }
            if (searching) {
                item(key = "found") {
                    if (found.isEmpty()) {
                        EmptyCard(stringResource(R.string.picker_no_results), icon = AppIcons.SearchEmpty)
                    } else {
                        FoundCategories(found, state.tree, onAdd, onEdit, onDelete)
                    }
                }
            } else if (groups.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        icon = AppIcons.Category,
                        title = stringResource(R.string.categories_empty),
                        body = stringResource(R.string.category_empty_hint),
                        // On widgets the button is at the bottom of the page: all of it but the tabs above.
                        modifier = if (inWidgets) {
                            Modifier.fillParentMaxHeight().padding(bottom = FinoraSize.touch + pageGap)
                        } else {
                            Modifier.fillParentMaxHeight(0.75f)
                        },
                        inset = PaddingValues(if (inWidgets) 0.dp else FinoraSpacing.xl),
                        // The mode hides Add (top bar too): no entry to the form mid-reorder.
                        actionLabel = if (state.reordering) null else stringResource(R.string.categories_add),
                        onAction = if (state.reordering) null else ({ onAdd(state.type, null) }),
                    )
                }
            } else {
                item(key = "tree") {
                    if (state.reordering) {
                        GroupedCard {
                            CategoryReorderTree(
                                nodes = state.tree.rootsOf(state.type),
                                group = SiblingGroup(state.type, null),
                                threads = emptyList(),
                                expanded = state.expanded,
                                listState = listState,
                                onToggle = onToggle,
                                onMove = onMove,
                            )
                        }
                    } else {
                        // Keyed by id: expanding a parent opens its rows without re-running (or handing their
                        // menu/chevron state to) every row below it.
                        PartingCard(groups, key = { it.first().category.id }, open = { it.first().isOpen }) { group ->
                            val threads = remember(group) { threadsOf(group.map { it.level }) }
                            group.forEachIndexed { rowIndex, row ->
                                key(row.category.id) {
                                    val content: @Composable () -> Unit = {
                                        CategoryListRow(
                                            row = row,
                                            threads = threads[rowIndex],
                                            subcategories = state.tree.node(row.category.id)?.children?.size ?: 0,
                                            onToggle = { onToggle(row.category.id) },
                                            onAddChild = { onAdd(row.category.type, row.category.id) },
                                            onEdit = { onEdit(row.category.id) },
                                            onDelete = { onDelete(row.category.id) },
                                            modifier = Modifier.staysInSight(row.isOpen, place),
                                        )
                                    }
                                    if (row.level == 0) {
                                        content()
                                    } else {
                                        // A child row opens and shuts in place with its parent; a collapsed one
                                        // composes nothing.
                                        AnimatedVisibility(
                                            visible = row.category.id in shown,
                                            enter = FinoraMotion.expandIn(reduceMotion),
                                            exit = FinoraMotion.collapseOut(reduceMotion),
                                        ) { content() }
                                    }
                                }
                            }
                            val parent = group.first()
                            AnimatedVisibility(
                                visible = parent.isOpen,
                                enter = FinoraMotion.expandIn(reduceMotion),
                                exit = FinoraMotion.collapseOut(reduceMotion),
                            ) { AddSubcategoryRow(parent.category.name) { onAdd(parent.category.type, parent.category.id) } }
                        }
                    }
                }
            }
        }
    }
}

/** The [rows] a search has found, one under another, each with what it belongs to. */
@Composable
private fun FoundCategories(
    rows: List<PickerRow>,
    tree: CategoryTree,
    onAdd: (CategoryType, Long?) -> Unit,
    onEdit: (Long) -> Unit,
    onDelete: (Long) -> Unit,
) = GroupedCard {
    rows.forEachIndexed { index, row ->
        val category = row.category
        key(category.id) {
            if (index > 0) FinoraDivider(start = ListRowInset, end = ListRowInset)
            CategoryListRow(
                row = row,
                threads = emptyList(),
                subcategories = tree.node(category.id)?.children?.size ?: 0,
                onToggle = {},
                onAddChild = { onAdd(category.type, category.id) },
                onEdit = { onEdit(category.id) },
                onDelete = { onDelete(category.id) },
                parent = tree.ancestorsOf(category.id).joinToString(" › ") { it.name }.ifEmpty { null },
            )
        }
    }
}

/** The row is open and has something to show. */
private val PickerRow.isOpen: Boolean get() = hasChildren && expanded

/** Where the list is on the screen, for the rows that must not go over its top. */
private class ListPlace(val state: LazyListState) {
    var coordinates: LayoutCoordinates? = null
}

/**
 * Opening a row can shut a long one above it, and all below moves up. While that lasts, the row that was [opened] does not
 * go over the top of the [list].
 */
@Composable
private fun Modifier.staysInSight(opened: Boolean, list: ListPlace): Modifier {
    if (!MaterialTheme.widgets) return this
    val row = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var wasOpen by remember { mutableStateOf(opened) }
    LaunchedEffect(opened) {
        val justOpened = opened && !wasOpen
        wasOpen = opened
        if (!justOpened) return@LaunchedEffect
        val from = withFrameMillis { it }
        while (withFrameMillis { it } - from < SHUTTING_MS) {
            val here = row[0]?.takeIf { it.isAttached } ?: continue
            val top = list.coordinates?.takeIf { it.isAttached }?.localPositionOf(here, Offset.Zero)?.y ?: continue
            if (top < 0f && !list.state.isScrollInProgress) list.state.scroll { scrollBy(top) }
        }
    }
    return onPlaced { row[0] = it }
}

/** Longer than a row takes to shut ([FinoraMotion.collapseOut]). */
private const val SHUTTING_MS = 600L

/** The last row of an open category, where it is a card of its own: one more inside it. */
@Composable
internal fun AddSubcategoryRow(parent: String, onClick: () -> Unit) {
    if (!MaterialTheme.widgets) return
    val whole = stringResource(R.string.category_add_subcategory_to, parent)
    ThreadedRow(listOf(false), tied = false) {
        ListRow(
            icon = {
                Box(Modifier.size(badgeSize(1)), contentAlignment = Alignment.Center) {
                    Icon(AppIcons.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(IconSize.Small))
                }
            },
            title = stringResource(R.string.category_subcategory),
            subtitle = null,
            trailing = {},
            modifier = Modifier.semantics { contentDescription = whole },
            onClick = onClick,
            role = Role.Button,
            titleColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun CategoryListRow(
    row: PickerRow,
    threads: List<Boolean>,
    subcategories: Int,
    onToggle: () -> Unit,
    onAddChild: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    /** What it belongs to, where the list does not show it. */
    parent: String? = null,
) {
    val c = row.category
    // The card shows what belongs together; a thread would say it twice.
    ThreadedRow(threads, modifier, tied = false) {
        ListRow(
            icon = { IconBadge(c.icon, c.color, ColorPalette.defaultFor(c.type), size = badgeSize(threads.size)) },
            title = c.name,
            subtitle = parent ?: if (subcategories > 0) {
                pluralStringResource(R.plurals.filter_subcategories_count, subcategories, subcategories)
            } else {
                null
            },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (row.hasChildren) ExpandChevron(row.expanded, onToggle)
                    MoreMenuButton(
                        buildList {
                            if (CategoryFormLogic.canAddSubcategory(row.level)) {
                                add(MenuAction(stringResource(R.string.category_add_subcategory), AppIcons.Add, onAddChild))
                            }
                            add(MenuAction(stringResource(R.string.action_edit), AppIcons.Edit, onEdit))
                            add(MenuAction(stringResource(R.string.action_delete), AppIcons.Delete, onDelete, destructive = true))
                        },
                    )
                }
            },
            onClick = onEdit,
        )
    }
}

/** Edit-mode tree: one [ReorderableColumn] per sibling group, the children's column beside its parent's row. */
@Composable
private fun CategoryReorderTree(
    nodes: List<CategoryNode>,
    group: SiblingGroup,
    threads: List<Boolean>,
    expanded: Set<Long>,
    listState: LazyListState,
    onToggle: (Long) -> Unit,
    onMove: (SiblingGroup, Int, Int) -> Unit,
) {
    val expandLabel = stringResource(R.string.action_expand)
    val collapseLabel = stringResource(R.string.action_collapse)
    ReorderableColumn(
        items = nodes,
        key = { it.category.id },
        onMove = { from, to -> onMove(group, from, to) },
        moveUpLabel = stringResource(R.string.reorder_move_up),
        moveDownLabel = stringResource(R.string.reorder_move_down),
        dragArea = ReorderDragArea.Row,
        scrollState = listState,
    ) { node, index, _ ->
        val own = if (group.parentId == null) emptyList() else threads + (index < nodes.lastIndex)
        val id = node.category.id
        val hasChildren = node.children.isNotEmpty()
        val open = hasChildren && id in expanded
        Column {
            if (own.isEmpty() && index > 0) FinoraDivider(start = ListRowInset, end = ListRowInset)
            // The chevron's own node is cleared, so the merged row carries expand / collapse.
            val toggle = if (hasChildren) {
                listOf(CustomAccessibilityAction(if (open) collapseLabel else expandLabel) { onToggle(id); true })
            } else {
                emptyList()
            }
            CategoryReorderRow(
                node = node,
                threads = own,
                expanded = open,
                onToggle = { onToggle(id) },
                modifier = Modifier.reorderRow(toggle),
                handleModifier = Modifier.dragHandle(),
            )
            if (open) {
                CategoryReorderTree(node.children, SiblingGroup(group.type, id), own, expanded, listState, onToggle, onMove)
            }
        }
    }
}

/** Compact edit-mode row: badge, name, the chevron for a parent, and a trailing drag handle. Not clickable. */
@Composable
private fun CategoryReorderRow(
    node: CategoryNode,
    threads: List<Boolean>,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier,
    handleModifier: Modifier,
) {
    val c = node.category
    ThreadedRow(threads, modifier, tied = false) {
        Row(
            Modifier
                .heightIn(min = FinoraSize.row)
                .fillMaxWidth()
                .padding(start = FinoraSpacing.md, end = FinoraSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
        ) {
            IconBadge(c.icon, c.color, ColorPalette.defaultFor(c.type), size = badgeSize(threads.size))
            Text(
                c.name,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (node.children.isNotEmpty()) ExpandChevron(expanded, onToggle, Modifier.clearAndSetSemantics {})
                ReorderHandle(handleModifier)
            }
        }
    }
}

/** The parent's expand / collapse button; it turns with a spring (snaps under reduce motion). */
@Composable
private fun ExpandChevron(expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val reduceMotion = rememberReduceMotion()
    val rotation = animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else FinoraMotion.rotate(),
        label = "chevron",
    )
    RoundIconButton(
        AppIcons.Expand,
        stringResource(if (expanded) R.string.action_collapse else R.string.action_expand),
        onToggle,
        modifier = modifier.graphicsLayer { rotationZ = rotation.value },
        contained = false,
    )
}

private fun badgeSize(level: Int): Dp = when (level) {
    0 -> FinoraSize.badgeLg
    1 -> FinoraSize.badge
    else -> FinoraSize.badgeSm
}

// ---- Delete confirmation ----

@Composable
private fun DeleteCategoryDialog(
    state: DeleteDialogState,
    onUncategorized: () -> Unit,
    onSuggested: () -> Unit,
    onChooseOther: () -> Unit,
    onReviewTransactions: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    FinoraAlert(
        title = stringResource(R.string.category_delete_title),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        confirmLabel = stringResource(R.string.action_delete),
        destructive = true,
        body = {
            DeleteDialogBody(
                state = state,
                onUncategorized = onUncategorized,
                onSuggested = onSuggested,
                onChooseOther = onChooseOther,
                onReviewTransactions = onReviewTransactions,
            )
        },
    )
}

@Composable
internal fun DeleteDialogBody(
    state: DeleteDialogState,
    onUncategorized: () -> Unit,
    onSuggested: () -> Unit,
    onChooseOther: () -> Unit,
    onReviewTransactions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val impact = state.impact
    val selected = DeleteDialogLogic.selectedOption(state)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
            IconBadge(state.icon, state.color, ColorPalette.defaultFor(state.type), size = FinoraSize.badgeLg)
            Text(state.categoryName, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
            if (DeleteDialogLogic.nothingToMove(impact)) {
                ImpactLine(AppIcons.Success, stringResource(R.string.category_delete_nothing))
            }
            if (impact.directOperationCount > 0) {
                ImpactLine(
                    AppIcons.Transfer,
                    pluralStringResource(R.plurals.category_delete_operations, impact.directOperationCount, impact.directOperationCount),
                )
            }
            if (impact.childCount > 0) {
                ImpactLine(
                    AppIcons.Category,
                    pluralStringResource(R.plurals.category_delete_children, impact.childCount, impact.childCount),
                )
            }
            if (impact.scheduleCount > 0) {
                ImpactLine(
                    AppIcons.Recurring,
                    pluralStringResource(R.plurals.category_delete_schedules, impact.scheduleCount, impact.scheduleCount),
                )
            }
        }
        if (DeleteDialogLogic.needsTarget(impact)) {
            if (impact.directOperationCount > 0) {
                Text(
                    stringResource(R.string.category_delete_direct_only_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextAction(stringResource(R.string.category_delete_review_transactions), onClick = onReviewTransactions)
            }
            Text(
                stringResource(R.string.category_delete_target),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() },
            )
            GroupedCard(Modifier.fillMaxWidth()) {
                val options = buildList<@Composable () -> Unit> {
                    if (impact.suggestedTarget != null && state.suggestedName != null) {
                        add {
                            TargetOption(state.suggestedName, selected == DeleteTargetOption.SUGGESTED, onSuggested)
                        }
                    }
                    add {
                        TargetOption(
                            stringResource(R.string.picker_uncategorized),
                            selected == DeleteTargetOption.UNCATEGORIZED, onUncategorized,
                        )
                    }
                    add {
                        TargetOption(
                            if (selected == DeleteTargetOption.OTHER && state.targetName != null) {
                                stringResource(R.string.category_delete_target_chosen, state.targetName)
                            } else {
                                stringResource(R.string.category_delete_choose_other)
                            },
                            selected == DeleteTargetOption.OTHER, onChooseOther,
                        )
                    }
                }
                options.forEachIndexed { index, option ->
                    if (index > 0) FinoraDivider(start = ListRowInset, end = ListRowInset)
                    option()
                }
            }
        }
        Text(
            stringResource(R.string.category_delete_confirm_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.failed) {
            Text(
                stringResource(R.string.category_form_error_generic),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun ImpactLine(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .offset(y = Dimens.Categories.ImpactIconDrop)
                .size(IconSize.Small),
        )
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun TargetOption(label: String, selected: Boolean, onClick: () -> Unit) {
    SelectableRow(
        title = label,
        selected = selected,
        onClick = onClick,
        control = RowControl.Radio,
        controlAtStart = true,
    )
}

// ---- Previews ----

private fun previewCategory(id: Long, name: String, icon: String, parent: Long? = null, type: CategoryType = CategoryType.EXPENSE) =
    Category(id, name, icon, null, type, parent, 0)

private fun previewState(empty: Boolean = false, reordering: Boolean = false, open: Set<Long> = setOf(1L)): CategoriesUiState {
    val tree = CategoryTree(
        if (empty) {
            emptyList()
        } else {
            listOf(
                previewCategory(1, "Food", "restaurant"),
                previewCategory(2, "Groceries", "shopping_cart", 1),
                previewCategory(3, "Cafes", "coffee", 1),
                previewCategory(4, "Transport", "directions_bus"),
                previewCategory(5, "Home", "home"),
            ) + if (open == setOf(1L)) {
                emptyList()
            } else {
                listOf(
                    previewCategory(6, "Public transport", "bus", 4),
                    previewCategory(7, "Season tickets", "ticket", 6),
                    previewCategory(8, "Taxi", "taxi", 4),
                )
            }
        },
    )
    return CategoriesUiState(
        tree = tree,
        type = CategoryType.EXPENSE,
        rows = CategoryPickerModel.rows(tree, CategoryType.EXPENSE, PickerMode.Assign(), open, query = ""),
        reordering = reordering,
        expanded = open,
        canReorder = !empty,
    )
}

@Composable
private fun CategoriesPreview(dark: Boolean, empty: Boolean = false, reordering: Boolean = false, open: Set<Long> = setOf(1L), searchFor: String = "") {
    PreviewTheme(dark) {
        CategoriesContent(previewState(empty, reordering, open), {}, {}, {}, { _, _ -> }, {}, {}, searchFor = searchFor)
    }
}

@Preview(showBackground = true, heightDp = 640, name = "Categories light")
@Composable
internal fun CategoriesPreviewLight() = CategoriesPreview(dark = false, empty = false)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 640, name = "Categories dark")
@Composable
private fun CategoriesPreviewDark() = CategoriesPreview(dark = true, empty = false)

@Preview(showBackground = true, heightDp = 480, name = "Categories empty light")
@Composable
internal fun CategoriesEmptyPreviewLight() = CategoriesPreview(dark = false, empty = true)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 480, name = "Categories empty dark")
@Composable
private fun CategoriesEmptyPreviewDark() = CategoriesPreview(dark = true, empty = true)

@Preview(showBackground = true, heightDp = 640, name = "Categories reorder light")
@Composable
internal fun CategoriesReorderLightPreview() = CategoriesPreview(dark = false, empty = false, reordering = true)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 640, name = "Categories reorder dark")
@Composable
private fun CategoriesReorderDarkPreview() = CategoriesPreview(dark = true, empty = false, reordering = true)

@Preview(showBackground = true, heightDp = 640, name = "Categories Shut light")
@Composable
private fun CategoriesShutLightPreview() = CategoriesPreview(dark = false, open = emptySet())

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 640, name = "Categories Shut dark")
@Composable
private fun CategoriesShutDarkPreview() = CategoriesPreview(dark = true, open = emptySet())

@Preview(showBackground = true, heightDp = 640, name = "Categories MiddleOpen light")
@Composable
private fun CategoriesMiddleOpenLightPreview() = CategoriesPreview(dark = false, open = setOf(4L))

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 640, name = "Categories MiddleOpen dark")
@Composable
private fun CategoriesMiddleOpenDarkPreview() = CategoriesPreview(dark = true, open = setOf(4L))

@Preview(showBackground = true, heightDp = 640, name = "Categories ThreeLevels light")
@Composable
private fun CategoriesThreeLevelsLightPreview() = CategoriesPreview(dark = false, open = setOf(4L, 6L))

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 640, name = "Categories ThreeLevels dark")
@Composable
private fun CategoriesThreeLevelsDarkPreview() = CategoriesPreview(dark = true, open = setOf(4L, 6L))

@Preview(showBackground = true, heightDp = 640, name = "Categories Search light")
@Composable
private fun CategoriesSearchLightPreview() = CategoriesPreview(dark = false, searchFor = "o")

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 640, name = "Categories Search dark")
@Composable
private fun CategoriesSearchDarkPreview() = CategoriesPreview(dark = true, searchFor = "o")

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 640, name = "Categories NotFound dark")
@Composable
private fun CategoriesNotFoundDarkPreview() = CategoriesPreview(dark = true, searchFor = "xyz")

@Composable
private fun DeletePreview(dark: Boolean) {
    PreviewTheme(dark) {
        DialogSurface {
            DeleteDialogBody(
                state = DeleteDialogState(
                    categoryId = 1, categoryName = "Food", type = CategoryType.EXPENSE,
                    impact = DeletionImpact(directOperationCount = 12, childCount = 2, suggestedTarget = 9, scheduleCount = 1),
                    target = ReassignTarget.To(9), suggestedName = "Living", targetName = "Living",
                    icon = "restaurant", color = null,
                ),
                onUncategorized = {}, onSuggested = {}, onChooseOther = {}, onReviewTransactions = {},
            )
        }
    }
}

@Preview(showBackground = true, name = "Delete light")
@Composable
internal fun DeletePreviewLight() = DeletePreview(dark = false)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, name = "Delete dark")
@Composable
private fun DeletePreviewDark() = DeletePreview(dark = true)
