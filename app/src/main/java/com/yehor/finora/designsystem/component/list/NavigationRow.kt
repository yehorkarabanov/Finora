package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.yehor.finora.designsystem.component.layout.isTight
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraAlpha

/**
 * A [ListRow] that opens something: an icon, [title] with an optional [subtitle], and [trailingIcon]: a chevron
 * for a screen or sheet, `OpenExternal` for the browser. A disabled row is dimmed and ignores taps.
 */
@Composable
fun NavigationRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    /** Unspecified is `primary`; `error` for a destructive row. */
    tint: Color = Color.Unspecified,
    trailingIcon: ImageVector = AppIcons.Next,
) {
    ListRow(
        icon = { RoundIcon(icon, tint.takeOrElse { MaterialTheme.colorScheme.primary }) },
        title = title,
        subtitle = subtitle,
        trailing = {
            Icon(trailingIcon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        modifier = if (enabled) {
            modifier
        } else {
            modifier.alpha(FinoraAlpha.DISABLED).semantics(mergeDescendants = true) {
                role = Role.Button
                disabled()
            }
        },
        onClick = if (enabled) onClick else null,
        onClickLabel = onClickLabel,
        role = Role.Button,
    )
}

/**
 * A line of a sheet that opens its own page: the [title] and, before the chevron, what is set there. The [value] is dimmer
 * until something is [chosen]; where there is little room it stands under the title.
 */
@Composable
fun ValueRow(title: String, value: String, chosen: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val ink = if (chosen) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    val tight = isTight()
    ListRow(
        icon = {},
        title = title,
        subtitle = value.takeIf { tight },
        subtitleColor = ink,
        titleWeight = bareWeight(),
        trailing = {
            if (!tight) Text(value, Modifier.widthIn(max = Dimens.Common.RowValue), ink, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(AppIcons.Next, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        modifier = modifier,
        onClick = onClick,
        role = Role.Button,
    )
}
