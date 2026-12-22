package com.yehor.finora.designsystem.component.list

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraAlpha

/**
 * A [ListRow] that opens something: an icon, [title] with an optional [subtitle], and a chevron ([trailing] replaces
 * it, e.g. with `OpenExternal` for the browser). A disabled row is dimmed and ignores taps.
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
    trailing: (@Composable () -> Unit)? = null,
) {
    ListRow(
        icon = { RoundIcon(icon, tint.takeOrElse { MaterialTheme.colorScheme.primary }) },
        title = title,
        subtitle = subtitle,
        trailing = trailing ?: {
            Icon(AppIcons.Next, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
