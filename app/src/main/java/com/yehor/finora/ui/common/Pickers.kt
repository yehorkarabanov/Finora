package com.yehor.finora.ui.common

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.AvatarPerson
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.input.PickerStrip
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.icon.IconGroup
import com.yehor.finora.designsystem.icon.IconKeys
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.model.CategoryType
import kotlin.math.roundToInt

/** The stored color of an account or category as its icon is drawn. */
@Composable
private fun storedTint(color: Long?, fallbackColor: Long): Color = MaterialTheme.finance.accent(ColorPalette.resolve(color, fallbackColor))

/** The icon of an account in its color, alone: for a line of small text, where an [IconBadge] is too much. */
@Composable
fun AccountGlyph(account: Account, modifier: Modifier = Modifier) = Icon(
    IconCatalog.get(account.icon),
    contentDescription = null,
    modifier = modifier.size(IconSize.Small),
    tint = storedTint(account.color, ColorPalette.ACCOUNT_DEFAULT),
)

/** An account that is somebody, as their first letter. */
@Composable
internal fun Account.avatar(): AvatarPerson = AvatarPerson(name, storedTint(color, ColorPalette.ACCOUNT_DEFAULT))

/** The colour a [category] is drawn in; [type] is for one that has none of its own. */
@Composable
internal fun categoryTint(category: Category, type: CategoryType): Color = storedTint(category.color, ColorPalette.defaultFor(type))

/** A round colored badge with an icon, used for accounts and categories. */
@Composable
fun IconBadge(icon: String?, color: Long?, fallbackColor: Long, modifier: Modifier = Modifier, size: Dp = FinoraSize.badge) {
    val tint = storedTint(color, fallbackColor)
    RoundIcon(IconCatalog.get(icon), tint, modifier, size)
}

@StringRes
private fun groupLabel(id: String): Int = when (id) {
    "food" -> R.string.icon_group_food
    "transport" -> R.string.icon_group_transport
    "home" -> R.string.icon_group_home
    "shopping" -> R.string.icon_group_shopping
    "health" -> R.string.icon_group_health
    "education" -> R.string.icon_group_education
    "leisure" -> R.string.icon_group_leisure
    "personal" -> R.string.icon_group_personal
    "finance" -> R.string.icon_group_finance
    "income" -> R.string.icon_group_income
    "everyday" -> R.string.icon_group_everyday
    "banks" -> R.string.icon_group_banks
    "investments" -> R.string.icon_group_investments
    else -> R.string.icon_group_other
}

/**
 * Icon field for the account and category forms: a compact row showing the current icon that opens
 * a searchable, grouped sheet. [selected] may be null or unknown; the row shows the default icon
 * and nothing is highlighted in the sheet. Place it inside a [GroupedCard].
 */
@Composable
fun IconPicker(
    groups: List<IconGroup>,
    selected: String?,
    color: Long?,
    fallbackColor: Long,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    IconPickerRow(selected, color, fallbackColor, onClick = { open = true }, modifier = modifier)
    if (open) IconPickerSheet(groups, selected, color, fallbackColor, onSelect, onDismiss = { open = false })
}

/** All icons of [groups] to choose from. */
@Composable
private fun IconPickerSheet(
    groups: List<IconGroup>,
    selected: String?,
    color: Long?,
    fallbackColor: Long,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) = FinoraSheet(onDismiss = onDismiss) {
    IconPickerSheetContent(
        groups = groups,
        selected = selected,
        color = color,
        fallbackColor = fallbackColor,
        onSelect = { onSelect(it); onDismiss() },
        modifier = Modifier.fillMaxHeight(0.9f),
    )
}

/** [IconPicker] as a titled strip of a few icons; "All" opens the rest. */
@Composable
internal fun IconStrip(
    groups: List<IconGroup>,
    selected: String?,
    color: Long?,
    fallbackColor: Long,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    TitledSection(stringResource(R.string.picker_icon), modifier, stringResource(R.string.picker_icon_all), { open = true }) {
        GroupedCard(Modifier.fillMaxWidth()) {
            val icons = remember(groups, selected) { stripIcons(groups.flatMap { it.keys }, selected) }
            val tint = storedTint(color, fallbackColor)
            PickerStrip(icons, selected, key = { it }) { key, chosen -> IconCircle(key, stringResource(IconCatalog.label(key)), chosen, tint, onSelect) }
        }
    }
    if (open) IconPickerSheet(groups, selected, color, fallbackColor, onSelect, onDismiss = { open = false })
}

/** The first icons of the strip: the chosen one first when it is not among them. */
internal fun stripIcons(all: List<String>, chosen: String?, count: Int = 12): List<String> {
    val icons = all.distinct()
    val first = icons.take(count)
    return if (chosen == null || chosen in first || chosen !in icons) first else listOf(chosen) + first.dropLast(1)
}

/** The form row: badge in the selected color, the "Icon" label with the icon's name, a chevron. */
@Composable
internal fun IconPickerRow(
    selected: String?,
    color: Long?,
    fallbackColor: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clickLabel = stringResource(R.string.picker_icon_choose)
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .fillMaxWidth()
            .pressScale(interaction, PressScale.ROW)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = clickLabel,
                onClick = onClick
            )
            .heightIn(min = FinoraSize.touch)
            .padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
    ) {
        IconBadge(selected, color, fallbackColor)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
            Text(
                stringResource(R.string.picker_icon),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(stringResource(IconCatalog.label(selected)), style = MaterialTheme.typography.bodyLarge)
        }
        Icon(AppIcons.Next, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Search field plus a grouped grid of 48dp circles. Selecting an icon calls [onSelect]. */
@Composable
internal fun IconPickerSheetContent(
    groups: List<IconGroup>,
    selected: String?,
    color: Long?,
    fallbackColor: Long,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = MaterialTheme.finance.accent(ColorPalette.resolve(color, fallbackColor))
    val resources = LocalResources.current
    val labels = remember(groups, resources) {
        groups.flatMap { it.keys }.associateWith { resources.getString(IconCatalog.label(it)) }
    }
    var query by rememberSaveable { mutableStateOf("") }
    val needle = query.trim()
    val visible = remember(groups, labels, needle) {
        if (needle.isEmpty()) {
            groups
        } else {
            groups.mapNotNull { group ->
                val keys = group.keys.filter { key ->
                    key.replace('_', ' ').contains(needle, ignoreCase = true) ||
                        labels.getValue(key).contains(needle, ignoreCase = true)
                }
                if (keys.isEmpty()) null else group.copy(keys = keys)
            }
        }
    }
    Column(modifier.fillMaxWidth()) {
        SearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = stringResource(R.string.picker_icon_search),
        )
        if (visible.isEmpty()) {
            EmptyCard(stringResource(R.string.picker_no_results), Modifier.padding(vertical = FinoraSpacing.sm), icon = AppIcons.SearchEmpty)
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(Dimens.Common.IconCell),
            modifier = Modifier.weight(1f, fill = false),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
            // Every icon brings the 8dp to the next line, so a title keeps the gaps it has over a card.
            contentPadding = PaddingValues(vertical = FinoraSpacing.sm),
        ) {
            visible.forEach { group ->
                item(key = "header-${group.id}", span = { GridItemSpan(maxLineSpan) }) {
                    SectionHeader(
                        stringResource(groupLabel(group.id)),
                        modifier = Modifier.semantics { heading() },
                    )
                }
                items(group.keys, key = { "${group.id}-$it" }) { key ->
                    IconOption(key, labels.getValue(key), key == selected, tint, onSelect)
                }
            }
        }
    }
}

@Composable
private fun IconOption(key: String, label: String, isSelected: Boolean, tint: Color, onSelect: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(bottom = FinoraSpacing.sm), contentAlignment = Alignment.Center) {
        IconCircle(key, label, isSelected, tint, onSelect)
    }
}

/** One icon to choose, on a circle of 48dp. */
@Composable
private fun IconCircle(key: String, label: String, isSelected: Boolean, tint: Color, onSelect: (String) -> Unit) {
    val description = stringResource(R.string.picker_icon_item, label)
    val interaction = remember { MutableInteractionSource() }
    Surface(
        shape = CircleShape,
        color = if (isSelected) tint.copy(alpha = FinoraAlpha.TINT) else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = if (isSelected) BorderStroke(FinoraSize.ring, tint) else hairline(),
        modifier = Modifier
            .size(FinoraSize.touch)
            .pressScale(interaction)
            .clip(CircleShape)
            .semantics { contentDescription = description; this.selected = isSelected }
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.RadioButton
            ) { onSelect(key) },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                IconCatalog.get(key),
                contentDescription = null,
                tint = if (isSelected) tint else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Grid of the palette colors. A [selected] color outside the palette selects none. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPicker(
    selected: Long?,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    // As many in a row as fit, spread from one edge to the other; the last row keeps to the same columns.
    Layout({ ColorPalette.colors.forEach { ColorSwatch(it, it == selected, onSelect) } }, modifier) { swatches, constraints ->
        val placed = swatches.map { it.measure(Constraints()) }
        val size = placed.maxOf { it.width }
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else size * placed.size
        val columns = (width / size).coerceIn(1, placed.size)
        val step = if (columns == 1) 0f else (width - size) / (columns - 1f)
        layout(width, placed.chunked(columns).size * size) {
            placed.forEachIndexed { index, swatch -> swatch.placeRelative((index % columns * step).roundToInt(), index / columns * size) }
        }
    }
}

/** [ColorPicker] as a titled strip. */
@Composable
internal fun ColorStrip(selected: Long?, onSelect: (Long) -> Unit, modifier: Modifier = Modifier) =
    TitledSection(stringResource(R.string.picker_color), modifier) {
        GroupedCard(Modifier.fillMaxWidth()) {
            PickerStrip(ColorPalette.colors, selected, key = { it }) { argb, chosen -> ColorSwatch(argb, chosen, onSelect) }
        }
    }

/** One colour of the palette, in the tone that it has in this look: 40dp in a target of 48dp. */
@Composable
private fun ColorSwatch(argb: Long, isSelected: Boolean, onSelect: (Long) -> Unit) {
    val description = stringResource(R.string.picker_color_item, ColorPalette.colors.indexOf(argb) + 1)
    val color = MaterialTheme.finance.swatch(argb)
    Box(
        Modifier
            .size(FinoraSize.touch)
            .clip(CircleShape)
            .semantics { contentDescription = description; this.selected = isSelected }
            .clickable(role = Role.RadioButton) { onSelect(argb) }
            .padding(FinoraSpacing.xs)
            .clip(CircleShape)
            .background(color)
            .then(if (isSelected) Modifier.border(FinoraSize.ring, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected) Icon(
            AppIcons.Check,
            contentDescription = null,
            tint = MaterialTheme.finance.inkOn(color),
            modifier = Modifier.padding(FinoraSpacing.xs)
        )
    }
}

@Preview(showBackground = true, name = "Icon row light")
@Composable
internal fun IconRowPreviewLight() = IconRowPreview(dark = false)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, name = "Icon row dark")
@Composable
private fun IconRowPreviewDark() = IconRowPreview(dark = true)

@Composable
private fun IconRowPreview(dark: Boolean) {
    PreviewTheme(dark) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(Modifier.padding(FinoraSpacing.lg), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg)) {
                GroupedCard {
                    IconPickerRow("restaurant", 0xFFEA6A0CL, ColorPalette.ACCOUNT_DEFAULT, {})
                    IconPickerRow("legacy-garbage", null, ColorPalette.ACCOUNT_DEFAULT, {})
                    ColorPicker(0xFFEA6A0CL, {}, Modifier.padding(FinoraSpacing.lg))
                }
            }
        }
    }
}

@Preview(showBackground = true, heightDp = 640, name = "Icon sheet light")
@Composable
internal fun IconSheetPreviewLight() = IconSheetPreview(dark = false)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 640, name = "Icon sheet dark")
@Composable
private fun IconSheetPreviewDark() = IconSheetPreview(dark = true)

@Composable
private fun IconSheetPreview(dark: Boolean) {
    PreviewTheme(dark) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            IconPickerSheetContent(
                groups = IconKeys.categoryGroups,
                selected = "coffee",
                color = 0xFFEA6A0CL,
                fallbackColor = ColorPalette.ACCOUNT_DEFAULT,
                onSelect = {},
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(horizontal = FinoraSpacing.xl),
            )
        }
    }
}
