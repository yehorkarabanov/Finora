package com.yehor.finora.designsystem.component.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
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
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hasDots

/**
 * A topic of the guide's table of contents, with a check mark once it was [seen]. In a look with dots its icon has the
 * [color] of its section, a stored colour of a category, and the [next] one is marked; elsewhere the icon says that it is new.
 */
@Composable
fun TopicRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    color: Long,
    seen: Boolean,
    next: Boolean,
    onClick: () -> Unit,
    onClickLabel: String,
    modifier: Modifier = Modifier,
) {
    val dots = hasDots()
    val scheme = MaterialTheme.colorScheme
    val tint = when {
        dots -> MaterialTheme.finance.accent(color)
        seen -> scheme.onSurfaceVariant
        else -> scheme.primary
    }
    ListRow(
        icon = { RoundIcon(icon, tint) },
        title = title,
        subtitle = subtitle,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
                if (next && dots) {
                    val spoken = stringResource(R.string.guide_topic_next)
                    NewMark(Modifier.semantics { contentDescription = spoken })
                }
                Icon(if (seen) AppIcons.Check else AppIcons.Next, contentDescription = null, tint = scheme.onSurfaceVariant)
            }
        },
        modifier = modifier,
        onClick = onClick,
        onClickLabel = onClickLabel,
        role = Role.Button,
    )
}
