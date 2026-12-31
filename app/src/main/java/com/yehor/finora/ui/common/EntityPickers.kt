package com.yehor.finora.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.yehor.finora.R
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.LocalBareRows
import com.yehor.finora.designsystem.component.list.PickExpander
import com.yehor.finora.designsystem.component.list.PickMark
import com.yehor.finora.designsystem.component.list.PickerGroup
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.ThreadedRow
import com.yehor.finora.designsystem.component.list.bareWeight
import com.yehor.finora.designsystem.component.list.fadesBelow
import com.yehor.finora.designsystem.component.list.levelStyle
import com.yehor.finora.designsystem.component.list.pickInk
import com.yehor.finora.designsystem.component.list.threadsOf
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.hasDots
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.CategoryType
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

// ---- Category tree picker ----

@HiltViewModel
class CategoryTreeViewModel @Inject constructor(
    repository: CategoryRepository,
) : ViewModel() {
    val tree: StateFlow<CategoryTree> = repository.observeAll()
        .map { CategoryTree(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoryTree(emptyList()))
}

/** How many rows stay over the chosen category when the picker opens on it. */
private const val ROWS_ABOVE_CHOSEN = 3

/** How far each category level is shifted to the right, in every list that shows the tree. */
internal val CategoryLevelIndent = FinoraSpacing.lg

/** Searchable, expandable tree of the categories of [type]. [onSelect] gets null for "no parent". */
@Composable
fun CategoryTreePicker(
    type: CategoryType,
    mode: PickerMode,
    onSelect: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    selectedId: Long? = null,
    viewModel: CategoryTreeViewModel = hiltViewModel(),
) {
    val tree by viewModel.tree.collectAsStateWithLifecycle()
    CategoryTreePickerContent(tree, type, mode, onSelect, modifier, selectedId)
}

@Composable
fun CategoryTreePickerContent(
    tree: CategoryTree,
    type: CategoryType,
    mode: PickerMode,
    onSelect: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    selectedId: Long? = null,
    onCreate: (() -> Unit)? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    // What the chosen one is in. Where the look has dots, the picker opens on it.
    val way = remember(tree, selectedId) { selectedId?.let { id -> tree.ancestorsOf(id).map { it.id } }.orEmpty() }
    val opened = if (hasDots()) way else emptyList()
    var expanded by rememberSaveable(opened) { mutableStateOf(opened) }
    val rows = CategoryPickerModel.rows(tree, type, mode, expanded.toSet(), query)
    val showNoParent = mode is PickerMode.Parent && query.isBlank()
    val list = rememberLazyListState(if (opened.isEmpty()) 0 else (rows.indexOfFirst { it.category.id == selectedId } - ROWS_ABOVE_CHOSEN).coerceAtLeast(0))

    Column(modifier) {
        SearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = stringResource(R.string.action_search),
            modifier = Modifier.padding(bottom = FinoraSpacing.sm),
        )
        PickerGroup(Modifier.fillMaxWidth().weight(1f, fill = false)) {
            LazyColumn(Modifier.fadesBelow { list.canScrollForward }, list) {
                if (showNoParent) {
                    item(key = "no-parent") {
                        ListRow(
                            icon = { RoundIcon(AppIcons.Category, MaterialTheme.colorScheme.onSurfaceVariant) },
                            title = stringResource(R.string.picker_no_parent),
                            subtitle = null,
                            trailing = { PickMark(selectedId == null) },
                            titleColor = pickInk(selectedId == null),
                            onClick = { onSelect(null) },
                            modifier = Modifier.semantics { selected = selectedId == null },
                        )
                    }
                }
                if (rows.isEmpty()) {
                    item(key = "empty") {
                        NoMatches()
                    }
                }
                val threads = threadsOf(rows.map { it.level })
                itemsIndexed(rows, key = { _, row -> row.category.id }) { index, row ->
                    val c = row.category
                    if (index > 0 || showNoParent) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                    ThreadedRow(threads[index], open = row.hasChildren && row.expanded && query.isBlank()) {
                        val bare = LocalBareRows.current
                        val chosen = c.id == selectedId
                        ListRow(
                            icon = { if (!bare || row.level == 0) IconBadge(c.icon, c.color, ColorPalette.defaultFor(c.type)) },
                            title = if (query.isBlank()) c.name else row.path,
                            subtitle = null,
                            trailing = {
                                val expand = { expanded = if (row.expanded) expanded - c.id else expanded + c.id }
                                if (bare) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
                                    PickMark(row.selectable && chosen)
                                    PickExpander(row.expanded.takeIf { row.hasChildren && query.isBlank() }, expand)
                                } else Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (row.hasChildren && query.isBlank()) {
                                        RoundIconButton(
                                            if (row.expanded) AppIcons.Collapse else AppIcons.Expand,
                                            stringResource(if (row.expanded) R.string.action_collapse else R.string.action_expand),
                                            expand,
                                        )
                                    }
                                    PickMark(row.selectable && chosen)
                                }
                            },
                            modifier = Modifier.semantics { selected = chosen },
                            titleColor = pickInk(chosen || (query.isBlank() && c.id in way)),
                            titleWeight = bareWeight(strong = row.level == 0 || chosen || c.id in way),
                            titleStyle = levelStyle(row.level),
                            onClick = if (row.selectable) ({ onSelect(c.id) }) else null,
                        )
                    }
                }
                if (onCreate != null) {
                    item(key = "create-category") {
                        if (rows.isNotEmpty() || showNoParent) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                        ListRow(
                            icon = { RoundIcon(AppIcons.Add, MaterialTheme.colorScheme.primary) },
                            title = stringResource(R.string.transaction_form_create_category),
                            subtitle = null,
                            trailing = {},
                            onClick = onCreate,
                            titleColor = pickInk(false),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Chooses the category of a transaction. [subject] says what it is for when the sheet opens away from it; [onCreate]
 * offers a new category.
 */
@Composable
fun CategoryPickerSheet(
    tree: CategoryTree,
    type: CategoryType,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
    onDismiss: () -> Unit,
    onCreate: (() -> Unit)? = null,
    subject: String? = null,
) {
    FinoraSheet(onDismiss = onDismiss) {
        if (subject != null) {
            SheetHeader(stringResource(R.string.transaction_form_category))
            Text(
                subject,
                Modifier.padding(bottom = FinoraSpacing.md),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        CategoryTreePickerContent(
            tree = tree,
            type = type,
            mode = PickerMode.Assign(),
            onSelect = onSelect,
            selectedId = selectedId,
            onCreate = onCreate,
            modifier = Modifier.padding(bottom = FinoraSpacing.lg),
        )
    }
}

// ---- Previews ----

private fun previewTree() = CategoryTree(
    listOf(
        com.yehor.finora.domain.category.Category(1, "Food", "restaurant", null, CategoryType.EXPENSE, null, 0),
        com.yehor.finora.domain.category.Category(2, "Groceries", "shopping_cart", null, CategoryType.EXPENSE, 1, 0),
        com.yehor.finora.domain.category.Category(3, "Transport", "directions_bus", null, CategoryType.EXPENSE, null, 0),
        com.yehor.finora.domain.category.Category(4, "Vegetables", "shopping_cart", null, CategoryType.EXPENSE, 2, 0),
        com.yehor.finora.domain.category.Category(5, "Cheese", "shopping_cart", null, CategoryType.EXPENSE, 2, 1),
        com.yehor.finora.domain.category.Category(6, "Bakery", "shopping_cart", null, CategoryType.EXPENSE, 1, 1),
    ),
)

@Composable
private fun PickerSheetPreview(dark: Boolean, selected: Long = 1L) {
    com.yehor.finora.designsystem.theme.PreviewTheme(dark) {
        androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.padding(FinoraSpacing.xl), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xl)) {
                CategoryTreePickerContent(
                    tree = previewTree(),
                    type = CategoryType.EXPENSE,
                    mode = if (selected == 1L) PickerMode.Parent() else PickerMode.Assign(),
                    onSelect = {},
                    selectedId = selected,
                    onCreate = {},
                )
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, heightDp = 900, name = "Category picker light")
@Composable
internal fun PickerSheetPreviewLight() = PickerSheetPreview(dark = false)

@androidx.compose.ui.tooling.preview.Preview(
    showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 900, name = "Category picker dark",
)
@Composable
private fun PickerSheetPreviewDark() = PickerSheetPreview(dark = true)

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, widthDp = 360, heightDp = 600, name = "Category picker, a subcategory chosen")
@Composable
private fun PickerSheetSubcategoryPreview() = PickerSheetPreview(dark = false, selected = 6L)

@androidx.compose.ui.tooling.preview.Preview(
    showBackground = true, backgroundColor = 0xFF0F1412, widthDp = 360, heightDp = 600, name = "Category picker, the third level chosen",
)
@Composable
private fun PickerSheetThirdLevelPreview() = PickerSheetPreview(dark = true, selected = 4L)
