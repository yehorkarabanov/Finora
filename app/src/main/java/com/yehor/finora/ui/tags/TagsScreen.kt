package com.yehor.finora.ui.tags

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.dialog.FinoraAlert
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.display.EmptyState
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.FinoraTextField
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.layout.PageScaffold
import com.yehor.finora.designsystem.component.layout.trimTarget
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.TitleRow
import com.yehor.finora.designsystem.component.menu.MenuAction
import com.yehor.finora.designsystem.component.menu.MoreMenuButton
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hasDots
import com.yehor.finora.designsystem.theme.pageGap
import com.yehor.finora.designsystem.theme.pageMargin
import com.yehor.finora.domain.tag.Tag
import com.yehor.finora.domain.tag.TagNameError
import com.yehor.finora.domain.tag.TagWithUsage
import com.yehor.finora.ui.common.ColorPicker
import com.yehor.finora.ui.common.TagBadge
import com.yehor.finora.ui.guide.PageGuide
import com.yehor.finora.ui.navigation.shellBottomPadding

@Composable
fun TagsScreen(
    onBack: () -> Unit,
    onShowTransactions: (Long) -> Unit,
    onAnalyze: (Long) -> Unit,
    viewModel: TagsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var sortOrder by rememberSaveable { mutableStateOf(TagSortOrder.MOST_USED) }

    TagsContent(
        state = state,
        query = query,
        sortOrder = sortOrder,
        onQueryChange = { query = it },
        onSortChange = { sortOrder = it },
        onBack = onBack,
        onAdd = viewModel::onAdd,
        onEdit = viewModel::onEdit,
        onDeleteRequest = viewModel::onDeleteRequest,
        onShowTransactions = onShowTransactions,
        onAnalyze = onAnalyze,
        onDismissDialog = viewModel::onDismissDialog,
        onSaveTag = viewModel::onSaveTag,
        onDismissDelete = viewModel::onDismissDelete,
        onConfirmDelete = viewModel::onConfirmDelete,
    )
}

@Composable
internal fun TagsContent(
    state: TagsUiState,
    query: String,
    sortOrder: TagSortOrder,
    onQueryChange: (String) -> Unit,
    onSortChange: (TagSortOrder) -> Unit,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (Tag) -> Unit,
    onDeleteRequest: (TagWithUsage) -> Unit,
    onShowTransactions: (Long) -> Unit,
    onAnalyze: (Long) -> Unit,
    onDismissDialog: () -> Unit,
    onSaveTag: (String, Long?) -> Unit,
    onDismissDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
) {
    PageScaffold(
        topBar = {
            Column {
                TopBar(stringResource(R.string.tags_title), onBack) {
                    if (state.tags.isNotEmpty()) {
                        RoundIconButton(AppIcons.Add, stringResource(R.string.tags_add), onAdd)
                    }
                }
                PageGuide()
            }
        },
    ) { padding ->
        if (state.tags.isEmpty()) {
            EmptyState(
                icon = AppIcons.Tag,
                title = stringResource(R.string.tags_empty_title),
                body = stringResource(R.string.tags_empty_body),
                modifier = Modifier.padding(padding).padding(bottom = shellBottomPadding),
                actionLabel = stringResource(R.string.tags_add),
                onAction = onAdd,
            )
        } else {
            TagsList(
                tags = state.tags,
                query = query,
                sortOrder = sortOrder,
                onQueryChange = onQueryChange,
                onSortChange = onSortChange,
                onEdit = onEdit,
                onDeleteRequest = onDeleteRequest,
                onShowTransactions = onShowTransactions,
                onAnalyze = onAnalyze,
                modifier = Modifier.fillMaxSize().padding(padding),
            )
        }

        state.dialogState?.let { dialogState ->
            TagEditSheet(state = dialogState, onDismiss = onDismissDialog, onSave = onSaveTag)
        }
        state.deleteState?.let { deleteState ->
            TagDeleteDialog(state = deleteState, onDismiss = onDismissDelete, onConfirm = onConfirmDelete)
        }
    }
}

@Composable
private fun TagsList(
    tags: List<TagWithUsage>,
    query: String,
    sortOrder: TagSortOrder,
    onQueryChange: (String) -> Unit,
    onSortChange: (TagSortOrder) -> Unit,
    onEdit: (Tag) -> Unit,
    onDeleteRequest: (TagWithUsage) -> Unit,
    onShowTransactions: (Long) -> Unit,
    onAnalyze: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val showSearch = TagsListLogic.showSearch(tags.size)
    val effectiveQuery = if (showSearch) query else ""
    val visible = TagsListLogic.visible(tags, effectiveQuery, sortOrder)

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = pageMargin, end = pageMargin, top = FinoraSpacing.sm, bottom = shellBottomPadding + FinoraSpacing.lg),
    ) {
        if (showSearch) {
            item(key = "search") {
                SearchField(
                    query = query,
                    onQueryChange = onQueryChange,
                    placeholder = stringResource(R.string.tag_search_hint),
                    modifier = Modifier.padding(bottom = FinoraSpacing.lg),
                )
            }
        }
        item(key = "header") {
            TitleRow(
                title = {
                    Text(
                        text = pluralStringResource(R.plurals.tag_count, visible.size, visible.size),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = it.semantics { heading() },
                    )
                },
                modifier = Modifier.padding(bottom = FinoraSpacing.sm),
            ) {
                if (tags.size > 1) {
                    val byUse = sortOrder == TagSortOrder.MOST_USED
                    FilterPill(
                        label = stringResource(if (byUse) R.string.tag_sort_most_used else R.string.tag_sort_name),
                        active = false,
                        onClick = { onSortChange(if (byUse) TagSortOrder.NAME else TagSortOrder.MOST_USED) },
                        leadingIcon = AppIcons.Sort,
                        onClickLabel = stringResource(R.string.tag_sort_change),
                        modifier = Modifier.trimTarget(),
                    )
                }
            }
        }
        if (visible.isEmpty()) {
            item(key = "no-results") {
                EmptyCard(stringResource(R.string.tag_no_results, effectiveQuery.trim()), icon = AppIcons.SearchEmpty)
            }
        } else {
            item(key = "tags") {
                GroupedCard(Modifier.fillMaxWidth()) {
                    visible.forEachIndexed { index, item ->
                        if (index > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                        TagRow(
                            item = item,
                            onClick = { onShowTransactions(item.tag.id) },
                            onEdit = { onEdit(item.tag) },
                            onDelete = { onDeleteRequest(item) },
                            onShowTransactions = { onShowTransactions(item.tag.id) },
                            onAnalyze = { onAnalyze(item.tag.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TagRow(
    item: TagWithUsage,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onShowTransactions: () -> Unit,
    onAnalyze: () -> Unit,
) {
    ListRow(
        icon = { TagBadge(color = item.tag.color?.let { MaterialTheme.finance.accent(it) }) },
        title = item.tag.name,
        subtitle = pluralStringResource(R.plurals.tags_usage_count, item.usageCount, item.usageCount),
        trailing = {
            MoreMenuButton(
                listOf(
                    MenuAction(stringResource(R.string.action_edit), AppIcons.Edit, onEdit),
                    MenuAction(stringResource(R.string.action_show_transactions), AppIcons.Next, onShowTransactions),
                    MenuAction(stringResource(R.string.action_analyze), AppIcons.Sort, onAnalyze),
                    MenuAction(stringResource(R.string.action_delete), AppIcons.Delete, onDelete, destructive = true),
                ),
            )
        },
        onClick = onClick,
    )
}

@Composable
private fun TagEditSheet(
    state: TagDialogState,
    onDismiss: () -> Unit,
    onSave: (String, Long?) -> Unit,
) {
    var name by rememberSaveable(state.tagId, state.isEdit) { mutableStateOf(state.name) }
    var color by rememberSaveable(state.tagId, state.isEdit) { mutableStateOf(state.color) }
    val focusRequester = remember { FocusRequester() }
    // Where the tag has a face, an existing one is looked at first.
    val dots = hasDots()
    LaunchedEffect(state.tagId, state.isEdit) { if (!dots || !state.isEdit) focusRequester.requestFocus() }

    FinoraSheet(onDismiss = onDismiss) {
        if (dots) {
            val keyboard = WindowInsets.ime
            val density = LocalDensity.current
            val typing by remember(keyboard, density) { derivedStateOf { keyboard.getBottom(density) > 0 } }
            TagFace(state, name, color, { name = it }, { color = it }, { onSave(name, color) }, Modifier.imePadding(), focusRequester, typing)
            return@FinoraSheet
        }
        TagEditSheetContent(
            state = state,
            name = name,
            color = color,
            onNameChange = { name = it },
            onColorChange = { color = it },
            onSave = { onSave(name, color) },
            nameFocusRequester = focusRequester,
            modifier = Modifier.imePadding(),
        )
    }
}

@Composable
internal fun TagEditSheetContent(
    state: TagDialogState,
    name: String,
    color: Long?,
    onNameChange: (String) -> Unit,
    onColorChange: (Long?) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    nameFocusRequester: FocusRequester? = null,
) {
    val action = TagFormLogic.action(name, state.isEdit)
    val enabled = TagFormLogic.isEnabled(action)

    // The fields scroll; the button stays under them, so it sits right above the keyboard when it is open.
    Column(
        modifier = modifier.padding(bottom = FinoraSpacing.lg),
    ) {
        SheetHeader(stringResource(if (state.isEdit) R.string.tag_form_edit_title else R.string.tag_form_new_title))

        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(pageGap),
        ) {
            GroupedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(FinoraSpacing.lg), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
                        TagBadge(color = color?.let { MaterialTheme.finance.accent(it) })
                        val trimmed = name.trim()
                        Text(
                            text = trimmed.ifEmpty { stringResource(R.string.tag_form_preview_placeholder) },
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (trimmed.isEmpty()) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    FinoraTextField(
                        value = name,
                        onValueChange = onNameChange,
                        label = stringResource(R.string.tag_form_name),
                        modifier = Modifier
                            .fillMaxWidth()
                            .let { if (nameFocusRequester != null) it.focusRequester(nameFocusRequester) else it },
                        error = tagNameError(state),
                        reserveErrorLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        onImeAction = { if (enabled) onSave() },
                    )
                }
            }
            GroupedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(FinoraSpacing.lg), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.picker_color),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        NoColorPill(selected = color == null, onClick = { onColorChange(null) })
                    }
                    ColorPicker(selected = color, onSelect = { onColorChange(it) })
                }
            }
        }

        PrimaryButton(
            text = tagCta(action),
            onClick = onSave,
            modifier = Modifier.padding(top = FinoraSpacing.lg),
            enabled = enabled,
        )
    }
}

/** What is wrong with the name of a tag, or null. */
@Composable
internal fun tagNameError(state: TagDialogState): String? = when {
    state.isDuplicate -> stringResource(R.string.tag_form_error_duplicate)
    state.error == TagNameError.EMPTY -> stringResource(R.string.tag_form_error_empty)
    state.error == TagNameError.TOO_LONG -> stringResource(R.string.tag_form_error_too_long)
    else -> null
}

@Composable
internal fun tagCta(action: TagFormAction): String = stringResource(
    when (action) {
        TagFormAction.CREATE -> R.string.tag_form_create
        TagFormAction.SAVE -> R.string.action_save
        TagFormAction.ENTER_NAME -> R.string.tag_form_error_empty
        TagFormAction.NAME_TOO_LONG -> R.string.tag_form_error_too_long
    },
)

@Composable
private fun NoColorPill(selected: Boolean, onClick: () -> Unit) {
    FilterPill(label = stringResource(R.string.tag_form_no_color), active = selected, onClick = onClick, modifier = Modifier.trimTarget())
}

@Composable
private fun TagDeleteDialog(
    state: TagDeleteDialogState,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    FinoraAlert(
        title = stringResource(R.string.tag_delete_title_named, state.tag.name),
        text = if (state.usageCount > 0) {
            pluralStringResource(R.plurals.tag_delete_body, state.usageCount, state.usageCount)
        } else {
            stringResource(R.string.tag_delete_body_unused)
        },
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        confirmLabel = stringResource(R.string.action_delete),
        destructive = true,
        icon = AppIcons.Delete,
    )
}

// region Previews

private fun sampleTags(): List<TagWithUsage> = listOf(
    TagWithUsage(Tag(1, "Vacation", 0xFF2563EB, 0), 12),
    TagWithUsage(Tag(2, "Work", 0xFF16A34A, 0), 5),
    TagWithUsage(Tag(3, "Gifts", null, 0), 1),
    TagWithUsage(Tag(4, "Unused", 0xFFDC2626, 0), 0),
)

@Composable
private fun PreviewList(dark: Boolean, state: TagsUiState) {
    PreviewTheme(dark) {
        TagsContent(
            state = state, query = "", sortOrder = TagSortOrder.MOST_USED,
            onQueryChange = {}, onSortChange = {}, onBack = {}, onAdd = {}, onEdit = {},
            onDeleteRequest = {}, onShowTransactions = {}, onAnalyze = {}, onDismissDialog = {},
            onSaveTag = { _, _ -> }, onDismissDelete = {}, onConfirmDelete = {},
        )
    }
}

@Preview(name = "Tags light", showBackground = true)
@Composable
internal fun TagsListLightPreview() = PreviewList(false, TagsUiState(tags = sampleTags()))

@Preview(name = "Tags dark", showBackground = true, backgroundColor = 0xFF0F1412)
@Composable
private fun TagsListDarkPreview() = PreviewList(true, TagsUiState(tags = sampleTags()))

@Preview(name = "Tags empty light", showBackground = true)
@Composable
internal fun TagsEmptyLightPreview() = PreviewList(false, TagsUiState())

@Preview(name = "Tags empty dark", showBackground = true, backgroundColor = 0xFF0F1412)
@Composable
private fun TagsEmptyDarkPreview() = PreviewList(true, TagsUiState())

@Composable
private fun PreviewSheet(dark: Boolean) {
    PreviewTheme(dark) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            TagEditSheetContent(
                modifier = Modifier.padding(horizontal = FinoraSpacing.xl),
                state = TagDialogState(isEdit = true, tagId = 1, name = "Vacation", color = 0xFF2563EB),
                name = "Vacation",
                color = 0xFF2563EB,
                onNameChange = {},
                onColorChange = {},
                onSave = {},
            )
        }
    }
}

@Preview(name = "Tag sheet light", showBackground = true)
@Composable
internal fun TagSheetLightPreview() = PreviewSheet(false)

@Preview(name = "Tag sheet dark", showBackground = true, backgroundColor = 0xFF0F1412)
@Composable
private fun TagSheetDarkPreview() = PreviewSheet(true)

// endregion
