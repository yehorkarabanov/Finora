package com.yehor.finora.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.catalog.DotsSheetPreview
import com.yehor.finora.designsystem.component.display.CloudEmblem
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.input.SegmentedPill
import com.yehor.finora.designsystem.component.list.BareRows
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.list.fadesBelow
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.icon.IconGroup
import com.yehor.finora.designsystem.icon.IconKeys
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance

/** The icon and the colour of an account or a category, large, in a cloud of dots. A tap opens [IconColorSheet]. */
@Composable
internal fun IconColorEmblem(
    groups: List<IconGroup>,
    icon: String?,
    color: Long?,
    fallbackColor: Long,
    onIcon: (String) -> Unit,
    onColor: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val name = stringResource(R.string.picker_icon) + ", " + stringResource(R.string.picker_color)
    Emblem(icon, color, fallbackColor, modifier.semantics { contentDescription = name }, onClick = { open = true })
    if (open) FinoraSheet(onDismiss = { open = false }) {
        IconColorSheet(groups, icon, color, fallbackColor, onIcon, onColor, Modifier.imePadding())
    }
}

@Composable
private fun Emblem(icon: String?, color: Long?, fallbackColor: Long, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) =
    CloudEmblem(storedTint(color, fallbackColor), IconCatalog.get(icon), modifier, onClick)

private const val ICON_COLUMNS = 6
private const val COLOR_COLUMNS = 7

/** Everything changes at once, so there is no button to confirm. The icon gives up its place where there is little height. */
@Composable
internal fun IconColorSheet(
    groups: List<IconGroup>,
    icon: String?,
    color: Long?,
    fallbackColor: Long,
    onIcon: (String) -> Unit,
    onColor: (Long) -> Unit,
    modifier: Modifier = Modifier,
    firstTab: Int = 0,
    firstQuery: String = "",
) = BoxWithConstraints(modifier.fillMaxWidth()) {
    var tab by rememberSaveable { mutableIntStateOf(firstTab) }
    var query by rememberSaveable { mutableStateOf(firstQuery) }
    val roomy = maxHeight >= Dimens.Common.EmblemRoom
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (roomy) Emblem(icon, color, fallbackColor)
        SegmentedPill(
            listOf(stringResource(R.string.picker_icon), stringResource(R.string.picker_color)),
            tab,
            onSelect = { tab = it },
            Modifier.padding(top = FinoraSpacing.sm),
        )
        if (tab == 0) {
            IconGrid(groups, icon, storedTint(color, fallbackColor), query, { query = it }, onIcon)
        } else {
            ColorGrid(
                ColorPalette.resolve(color, fallbackColor),
                onColor,
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(top = FinoraSpacing.lg, bottom = FinoraSpacing.xl),
            )
        }
    }
}

@Composable
private fun ColumnScope.IconGrid(
    groups: List<IconGroup>,
    selected: String?,
    tint: Color,
    query: String,
    onQuery: (String) -> Unit,
    onSelect: (String) -> Unit,
) {
    val resources = LocalResources.current
    val labels = remember(groups, resources) { iconLabels(groups, resources) }
    val needle = query.trim()
    val visible = remember(groups, labels, needle) { matchingIcons(groups, labels, needle) }
    SearchField(query, onQuery, stringResource(R.string.picker_icon_search), Modifier.padding(top = FinoraSpacing.lg))
    if (visible.isEmpty()) {
        EmptyCard(stringResource(R.string.picker_no_results), Modifier.padding(vertical = FinoraSpacing.sm), icon = AppIcons.SearchEmpty)
        return
    }
    val state = rememberLazyGridState()
    BareRows {
        LazyVerticalGrid(
            GridCells.Fixed(ICON_COLUMNS),
            Modifier.weight(1f, fill = false).fadesBelow { state.canScrollForward }.selectableGroup(),
            state,
            contentPadding = PaddingValues(top = FinoraSpacing.sm, bottom = FinoraSpacing.lg),
        ) {
            if (needle.isEmpty()) visible.forEach { group ->
                item(key = "header-${group.id}", span = { GridItemSpan(maxLineSpan) }) { SectionHeader(stringResource(groupLabel(group.id))) }
                items(group.keys, key = { "${group.id}-$it" }) { key -> IconChoice(key, labels.getValue(key), key == selected, tint, onSelect) }
            } else {
                // Found icons are few: they stand together, each of them once.
                items(visible.flatMap { it.keys }.distinct(), key = { it }) { key -> IconChoice(key, labels.getValue(key), key == selected, tint, onSelect) }
            }
        }
    }
}

/** One icon without a circle; the chosen one is on a full circle of the colour. */
@Composable
private fun IconChoice(key: String, label: String, isSelected: Boolean, tint: Color, onSelect: (String) -> Unit) {
    val description = stringResource(R.string.picker_icon_item, label)
    Box(
        Modifier
            .fillMaxWidth()
            .height(FinoraSize.touch)
            .semantics { contentDescription = description; selected = isSelected }
            .clickable(interactionSource = null, indication = null, role = Role.RadioButton) { onSelect(key) },
        Alignment.Center,
    ) {
        Box(Modifier.size(Dimens.Common.ChosenIcon).clip(CircleShape).then(if (isSelected) Modifier.background(tint) else Modifier), Alignment.Center) {
            Icon(IconCatalog.get(key), null, tint = if (isSelected) MaterialTheme.finance.inkOn(tint) else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The palette, seven colours in a row. */
@Composable
internal fun ColorGrid(selected: Long?, onSelect: (Long) -> Unit, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth().selectableGroup()) {
    ColorPalette.colors.chunked(COLOR_COLUMNS).forEach { line ->
        Row(Modifier.fillMaxWidth()) {
            line.forEach { argb ->
                Box(Modifier.weight(1f), Alignment.Center) { ColorSwatch(argb, argb == selected, onSelect, small = true) }
            }
            repeat(COLOR_COLUMNS - line.size) { Box(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun SheetPreview(dark: Boolean, tab: Int = 0, query: String = "", icon: String = "coffee", color: Long = ColorPalette.colors[2]) = DotsSheetPreview(dark) {
    IconColorSheet(IconKeys.categoryGroups, icon, color, ColorPalette.ACCOUNT_DEFAULT, {}, {}, Modifier.fillMaxHeight(), tab, query)
}

@Preview(widthDp = 360, heightDp = 720, name = "Icon and colour, icons")
@Composable
private fun IconTabPreview() = SheetPreview(dark = true)

@Preview(widthDp = 360, heightDp = 560, name = "Icon and colour, colours")
@Composable
private fun ColorTabPreview() = SheetPreview(dark = false, tab = 1)

@Preview(widthDp = 360, heightDp = 560, name = "Icon and colour, a search")
@Composable
private fun IconSearchPreview() = SheetPreview(dark = true, query = "car", icon = "car", color = ColorPalette.colors[11])

@Preview(widthDp = 640, heightDp = 320, name = "Icon and colour, a phone on its side")
@Composable
private fun IconSidewaysPreview() = SheetPreview(dark = true)
