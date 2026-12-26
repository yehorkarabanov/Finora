package com.yehor.finora.designsystem.component.menu

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconSize
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.LocalOnSheet
import com.yehor.finora.designsystem.theme.hairline

/** One line of a [FinoraMenu]. [destructive] (Delete) draws the icon and the label in `error`. */
data class MenuAction(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val destructive: Boolean = false,
)

/** Drop-down menu anchored to the box around it. Choosing an item closes the menu, then runs its action. */
@Composable
fun FinoraMenu(expanded: Boolean, onDismiss: () -> Unit, items: List<MenuAction>, modifier: Modifier = Modifier) {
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

/** The items of a [FinoraMenu]: [onChoose], then the action. The guide shows them on its phone, where no window can open. */
@Composable
internal fun MenuItems(items: List<MenuAction>, onChoose: () -> Unit, itemModifier: (Int) -> Modifier = { Modifier }) {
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

/** The "⋯" button of a screen, a row or a sheet, with its menu. */
@Composable
fun MoreMenuButton(
    items: List<MenuAction>,
    modifier: Modifier = Modifier,
    contentDescription: String = stringResource(R.string.action_more_options),
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        RoundIconButton(AppIcons.More, contentDescription, { open = true })
        FinoraMenu(open, { open = false }, items)
    }
}
