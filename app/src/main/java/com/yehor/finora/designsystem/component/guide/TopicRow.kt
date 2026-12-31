package com.yehor.finora.designsystem.component.guide

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.NewMark
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.widget.ActionSquare
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.finance

/** A topic of the guide's table of contents, with a check mark once it was [seen]; until then its icon says that it is new. */
@Composable
fun TopicRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    seen: Boolean,
    onClick: () -> Unit,
    onClickLabel: String,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    ListRow(
        icon = { RoundIcon(icon, if (seen) scheme.onSurfaceVariant else scheme.primary) },
        title = title,
        subtitle = subtitle,
        trailing = { Icon(if (seen) AppIcons.Check else AppIcons.Next, contentDescription = null, tint = scheme.onSurfaceVariant) },
        modifier = modifier,
        onClick = onClick,
        onClickLabel = onClickLabel,
        role = Role.Button,
    )
}

/**
 * A topic as a widget: its icon in the [color] of its section, a stored colour of a category, and in the corner a check mark
 * once it was [seen] or the red dot of the [next] one.
 */
@Composable
fun TopicSquare(
    icon: ImageVector,
    title: String,
    subtitle: String,
    color: Long,
    seen: Boolean,
    next: Boolean,
    onClick: () -> Unit,
    onClickLabel: String,
    modifier: Modifier = Modifier,
) = ActionSquare(
    icon, title, subtitle, MaterialTheme.finance.accent(color), onClick, modifier,
    onClickLabel = onClickLabel,
    mark = {
        if (next) {
            val spoken = stringResource(R.string.guide_topic_next)
            NewMark(Modifier.semantics { contentDescription = spoken })
        } else if (seen) {
            Icon(AppIcons.Check, contentDescription = null, Modifier.size(IconSize.Medium), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    },
)
