package com.yehor.finora.designsystem.component.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.nothing.menu.MenuTiles
import com.yehor.finora.designsystem.nothing.menu.TileMenu
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.hairline
import com.yehor.finora.designsystem.theme.hasDots
import com.yehor.finora.designsystem.theme.nothing.LocalOnSheet

/** One line of a [FinoraMenu]. [destructive] (Delete) draws the icon and the label in `error`. */
data class MenuAction(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val destructive: Boolean = false,
)

/**
 * Menu anchored to the box around it. Choosing an item closes the menu, then runs its action. It drops down, or, in a look
 * with dots, lifts the [ListRow][com.yehor.finora.designsystem.component.list.ListRow] around it and shows the actions as
 * tiles over the page.
 */
@Composable
fun FinoraMenu(expanded: Boolean, onDismiss: () -> Unit, items: List<MenuAction>, modifier: Modifier = Modifier) {
    if (hasDots()) {
        val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
        Spacer(modifier.onGloballyPositioned { place[0] = it.parentLayoutCoordinates })
        TileMenu(expanded, onDismiss, items, LocalLiftableRow.current) { place[0]?.onScreen() ?: Rect.Zero }
        return
    }
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = modifier,
        shape = FinoraShape.lg,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        border = hairline(),
    ) {
        CompositionLocalProvider(LocalOnSheet provides true) { MenuItems(items, onChoose = onDismiss) }
    }
}

/** The lines of a menu that drops down: [onChoose], then the action. */
@Composable
private fun MenuItems(items: List<MenuAction>, onChoose: () -> Unit, itemModifier: (Int) -> Modifier = { Modifier }) {
    val scheme = MaterialTheme.colorScheme
    items.forEachIndexed { index, item ->
        DropdownMenuItem(
            text = { Text(item.label, style = MaterialTheme.typography.bodyLarge) },
            leadingIcon = { Icon(item.icon, contentDescription = null, modifier = Modifier.size(IconSize.Default)) },
            onClick = {
                onChoose()
                item.onClick()
            },
            modifier = itemModifier(index),
            colors = MenuDefaults.itemColors(
                textColor = if (item.destructive) scheme.error else scheme.onSurface,
                leadingIconColor = if (item.destructive) scheme.error else scheme.onSurfaceVariant,
            ),
        )
    }
}

/** An open menu on the drawn phone of the guide: its items on a card, or tiles, which are cards themselves. */
@Composable
internal fun MenuCard(items: List<MenuAction>, itemModifier: (Int) -> Modifier = { Modifier }) {
    if (hasDots()) {
        MenuTiles(items, onChoose = { it.onClick() }, Modifier.fillMaxWidth(), itemModifier)
        return
    }
    Column(
        Modifier
            .width(IntrinsicSize.Max)
            .clip(FinoraShape.lg)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(hairline(), FinoraShape.lg)
            .padding(vertical = FinoraSpacing.sm),
    ) {
        MenuItems(items, onChoose = {}, itemModifier)
    }
}

/** The "⋯" button of a screen, a row or a sheet, with its menu. */
@Composable
fun MoreMenuButton(
    items: List<MenuAction>,
    modifier: Modifier = Modifier,
    contentDescription: String = stringResource(R.string.action_more_options),
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        MoreButton(contentDescription) { open = true }
        FinoraMenu(open, { open = false }, items)
    }
}

/** Its button alone. In a look with dots they stand bare, without the circle of the other round buttons. */
@Composable
fun MoreButton(contentDescription: String?, onClick: () -> Unit) = RoundIconButton(AppIcons.More, contentDescription, onClick, contained = !hasDots())
