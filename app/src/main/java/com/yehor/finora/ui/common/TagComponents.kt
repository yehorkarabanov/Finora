package com.yehor.finora.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.display.FinoraBadge
import com.yehor.finora.designsystem.component.display.TintedBadge
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.input.SegmentedPill
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.tag.Tag
import com.yehor.finora.domain.tag.TagMatchMode
import com.yehor.finora.domain.tag.TagNameRules

/** Pill for a selected tag, tinted by its color; when [onRemove] is given, a remove button follows it. */
@Composable
fun TagChip(tag: Tag, onRemove: (() -> Unit)? = null) {
    val color = tag.color?.let { MaterialTheme.finance.accent(it) }
    TagPill(label = tag.name, color = color, onRemove = onRemove)
}

@Composable
private fun TagPill(label: String, color: Color?, onRemove: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val badge = Modifier.weight(1f, fill = false)
        if (color != null) TintedBadge(label, color, badge) else FinoraBadge(label, badge)
        if (onRemove != null) {
            RoundIconButton(AppIcons.Close, stringResource(R.string.action_remove), onRemove)
        }
    }
}

/** A tag typed in the picker that does not exist yet; removable until the form is saved. */
@Composable
internal fun PendingTagChip(name: String, onRemove: () -> Unit) {
    TagPill(label = stringResource(R.string.tag_picker_new_suffix, name), color = null, onRemove = onRemove)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagPicker(
    allTags: List<Tag>,
    selectedTagIds: Set<Long>,
    pendingTagNames: List<String>,
    onToggleTag: (Long) -> Unit,
    onAddPendingTag: (String) -> Unit,
    onRemovePendingTag: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    val normalizedQuery = TagNameRules.normalize(query)
    val queryKey = TagNameRules.key(query)

    val selectedTags = allTags.filter { it.id in selectedTagIds }
    val matchingTags = if (query.isBlank()) {
        allTags.filter { it.id !in selectedTagIds }
    } else {
        allTags.filter { it.id !in selectedTagIds && TagNameRules.key(it.name).contains(queryKey) }
    }
    val exactMatchExists = allTags.any { TagNameRules.key(it.name) == queryKey } ||
        pendingTagNames.any { TagNameRules.key(it) == queryKey }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (selectedTags.isNotEmpty() || pendingTagNames.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                selectedTags.forEach { tag ->
                    TagChip(tag = tag, onRemove = { onToggleTag(tag.id) })
                }
                pendingTagNames.forEach { name ->
                    PendingTagChip(name = name, onRemove = { onRemovePendingTag(name) })
                }
            }
        }

        SearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = stringResource(R.string.transaction_form_tags),
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            matchingTags.take(10).forEach { tag ->
                FilterPill(
                    label = tag.name,
                    active = false,
                    onClick = {
                        onToggleTag(tag.id)
                        query = ""
                    },
                )
            }
            if (normalizedQuery.isNotBlank() && !exactMatchExists) {
                FilterPill(
                    label = stringResource(R.string.tag_picker_create, normalizedQuery),
                    active = true,
                    onClick = {
                        onAddPendingTag(normalizedQuery)
                        query = ""
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagFilterPicker(
    allTags: List<Tag>,
    selectedTagIds: Set<Long>,
    tagMode: TagMatchMode,
    onToggleTag: (Long) -> Unit,
    onModeChange: (TagMatchMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (selectedTagIds.size >= 2) {
            SegmentedPill(
                options = listOf(
                    stringResource(R.string.filter_tag_mode_any),
                    stringResource(R.string.filter_tag_mode_all),
                ),
                selected = if (tagMode == TagMatchMode.ANY) 0 else 1,
                onSelect = { onModeChange(if (it == 0) TagMatchMode.ANY else TagMatchMode.ALL) },
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            allTags.forEach { tag ->
                FilterPill(
                    label = tag.name,
                    active = tag.id in selectedTagIds,
                    onClick = { onToggleTag(tag.id) },
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Previews
// ---------------------------------------------------------------------------

private val PreviewTags = listOf(
    Tag(1, "groceries", 0xFF2E7D32L, 0L),
    Tag(2, "trip", null, 0L),
    Tag(3, "work", 0xFF1565C0L, 0L),
    Tag(4, "gifts", null, 0L),
)

@Composable
private fun TagPickerPreview(dark: Boolean) {
    PreviewTheme(dark) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                TagPicker(PreviewTags, setOf(1L), listOf("holiday"), {}, {}, {})
                TagFilterPicker(PreviewTags, setOf(1L, 3L), TagMatchMode.ANY, {}, {})
            }
        }
    }
}

@Preview(showBackground = true, name = "Tag pickers light")
@Composable
private fun TagPickerLightPreview() = TagPickerPreview(dark = false)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, name = "Tag pickers dark")
@Composable
private fun TagPickerDarkPreview() = TagPickerPreview(dark = true)
