package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.component.layout.isTight
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize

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

/** Where the title of a [ConditionRow] starts, and the line between two of them. */
val ConditionRowInset: Dp = FinoraSpacing.lg + IconSize.Medium + FinoraSpacing.md

/**
 * One of a few conditions under each other on a card: a plain [icon], the [title] and at the end what is set, dimmer until
 * something is [chosen]. A long [value] is a size smaller, and only then cut before the [note] after it; where there is little room
 * both stand under the title in full. When not [enabled] it cannot be pressed and looks the same: that is only for a moment.
 */
@Composable
fun ConditionRow(
    icon: ImageVector,
    title: String,
    value: String,
    chosen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyMedium
    val ink = if (chosen) scheme.onSurface else scheme.onSurfaceVariant
    val after = note?.let { " · $it" }.orEmpty()
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .fillMaxWidth()
            .pressScale(interaction, PressScale.ROW)
            .clickable(interaction, LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = Dimens.Lists.ConditionHeight)
            .padding(horizontal = FinoraSpacing.lg, vertical = FinoraSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, Modifier.size(IconSize.Medium), tint = scheme.onSurfaceVariant)
        val name = @Composable { Text(title, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface) }
        if (isTight()) {
            Column(Modifier.weight(1f)) {
                name()
                Text(value + after, color = ink, style = style)
            }
            RowArrow(Modifier.size(IconSize.Small))
        } else {
            name()
            Row(Modifier.weight(1f), Arrangement.End, Alignment.CenterVertically) {
                Text(
                    value, Modifier.weight(1f, fill = false), ink,
                    autoSize = TextAutoSize.StepBased(MaterialTheme.typography.bodySmall.fontSize, style.fontSize),
                    style = style, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (note != null) Text(after, color = ink, style = style, maxLines = 1)
                RowArrow(Modifier.padding(start = FinoraSpacing.xs).size(IconSize.Small))
            }
        }
    }
}
