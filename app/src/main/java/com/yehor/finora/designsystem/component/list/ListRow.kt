package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.offset
import com.yehor.finora.designsystem.component.layout.countTargetAs
import com.yehor.finora.designsystem.component.menu.InLiftableRow
import com.yehor.finora.designsystem.component.menu.liftable
import com.yehor.finora.designsystem.component.menu.rememberLiftableRow
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing

/** Horizontal padding of a [ListRow]; dividers between rows are inset by the same amount. */
val ListRowInset: Dp = FinoraSpacing.md

/** Start inset of whatever lines up with a row's title after its 36dp icon: row padding + icon + gap (60dp). */
val ListRowIconInset: Dp = ListRowInset + FinoraSize.badge + FinoraSpacing.md

/**
 * Standard list row, at least [FinoraSize.row] tall: leading [icon], title/subtitle, [trailing] (a control in a 48dp target
 * does not make the row taller); tappable and long-pressable when handlers are given.
 * [onClickLabel] and [role] describe the tap to accessibility services (e.g. "Show details", `Role.Button`).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ListRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String?,
    trailing: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    role: Role? = null,
    /** `FontWeight.SemiBold` for money rows (a transaction, a schedule), so they match `TransactionRow`. */
    titleWeight: FontWeight? = null,
    /** Unspecified is `onSurface`; `onSurfaceVariant` for an archived or paused row. */
    titleColor: Color = Color.Unspecified,
    /** Unspecified is `onSurfaceVariant`; `primary` for a second line that says what the user set. */
    subtitleColor: Color = Color.Unspecified,
    /** Of the second line itself, for a `labelDot` before it; its style is `bodySmall`. */
    subtitleModifier: Modifier = Modifier,
    /** More lines right under the second one, inside the row's tap area, as wide as the row is after a 36dp icon. */
    below: (@Composable ColumnScope.() -> Unit)? = null,
    /** Drawn instead of [title], in its style and color. It says the same to a screen reader. */
    titleContent: (@Composable () -> Unit)? = null,
    /** Null is `bodyLarge`; see [levelStyle]. */
    titleStyle: TextStyle? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val clickable = if (onClick != null || onLongClick != null) {
        Modifier
            .pressScale(interaction, PressScale.ROW)
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClickLabel = onClickLabel,
                role = role,
                onClick = { onClick?.invoke() },
                onLongClick = onLongClick,
            )
    } else {
        Modifier
    }
    val lifted = rememberLiftableRow(title, subtitle)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .liftable(lifted)
            .then(clickable)
            .heightIn(min = rowMinHeight)
            .padding(horizontal = rowInset, vertical = rowAir),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
            ) {
                icon()
                Column(Modifier.weight(1f)) {
                    val titled = titleStyle ?: MaterialTheme.typography.bodyLarge
                    val ink = titleColor.takeOrElse { MaterialTheme.colorScheme.onSurface }
                    if (titleContent != null) {
                        // The style itself, not merged with the one around the row: it is the same text either way.
                        val style = titled.copy(fontWeight = titleWeight ?: titled.fontWeight)
                        CompositionLocalProvider(LocalContentColor provides ink, LocalTextStyle provides style, content = titleContent)
                    } else {
                        Text(
                            title,
                            style = titled,
                            fontWeight = titleWeight,
                            color = ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (subtitle != null) {
                        Text(
                            subtitle,
                            subtitleModifier,
                            style = MaterialTheme.typography.bodySmall,
                            color = subtitleColor.takeOrElse { MaterialTheme.colorScheme.onSurfaceVariant },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Row(
                Modifier.rowEnd().countTargetAs(rowMinHeight - rowAir * 2),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
            ) { InLiftableRow(lifted, trailing) }
        }
        if (below != null) Column(Modifier.padding(start = rowIcon() + FinoraSpacing.md), content = below)
    }
}

/** The gap before what stands at the end of a row; without anything there is no gap. The icon keeps its room beside it. */
private fun Modifier.rowEnd(): Modifier = layout { measurable, constraints ->
    val gap = FinoraSpacing.md.roundToPx()
    val end = measurable.measure(constraints.copy(minWidth = 0).offset(horizontal = -gap - (ListRowIconInset - ListRowInset).roundToPx()))
    val width = if (end.width == 0) 0 else end.width + gap
    layout(width, end.height) { if (width > 0) end.placeRelative(gap, 0) }
}
