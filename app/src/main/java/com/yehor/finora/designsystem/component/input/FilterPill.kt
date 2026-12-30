package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.Avatar
import com.yehor.finora.designsystem.component.display.AvatarPerson
import com.yehor.finora.designsystem.component.layout.drawnPart
import com.yehor.finora.designsystem.component.list.controlSurface
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.hasDots
import com.yehor.finora.designsystem.theme.nothing.Dots
import com.yehor.finora.designsystem.theme.onAccent
import kotlin.math.roundToInt

/**
 * Filter chip: a 32dp visible pill inside a 48dp touch target. Active shows the primary soft tint and, when
 * [onClear] is given, a clear glyph (a separate 48dp target). [leadingIcon] / [trailingIcon] are 16dp and
 * tinted like the label; [person] stands there as a 24dp [Avatar] instead, for a pill that takes somebody in or out. A [value]
 * after the label is never cut: a long label gives way to it. Press scale and ripple are drawn on the visible pill, not on the touch target.
 * Disabled ([enabled] = false) dims the pill to [FinoraAlpha.DISABLED] and never shows the active tint or the clear glyph;
 * it still calls [onClick] so the caller can explain why, and [disabledReason] is exposed as the state description.
 * [absent] is for one of several people who is left out: where the look has dots, only a dotted outline is left of their pill.
 */
@Composable
fun FilterPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onClear: (() -> Unit)? = null,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    enabled: Boolean = true,
    disabledReason: String? = null,
    onClickLabel: String? = null,
    person: AvatarPerson? = null,
    value: String? = null,
    absent: Boolean = false,
    /** The active one is filled like the main button: a choice of its own on a sheet, not a filter over a list. */
    strong: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val isActive = active && enabled
    val showClear = isActive && onClear != null
    val filled = isActive && strong
    val content = if (filled) MaterialTheme.onAccent else if (isActive) scheme.primary else scheme.onSurfaceVariant
    val leftOut = absent && hasDots()
    val interaction = remember { MutableInteractionSource() }
    val pill = Modifier
        .drawnPart()
        .heightIn(min = FinoraSize.pill)
        .alpha(if (enabled) 1f else FinoraAlpha.DISABLED)
        .pressScale(interaction)
        .clip(PillShape)
        .then(if (filled) Modifier.background(scheme.primaryContainer) else if (leftOut) Modifier.dottedOutline(scheme.onSurfaceVariant) else Modifier.controlSurface(chosen = isActive, oneOf = true))
    Box(
        modifier
            .heightIn(min = FinoraSize.touch)
            .semantics {
                selected = isActive
                if (!enabled && disabledReason != null) stateDescription = disabledReason
            }
            .clickable(interactionSource = interaction, indication = null, onClickLabel = onClickLabel, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = pill
                // As wide as all it holds. In a row that scrolls sideways the width has no limit, and the label's weight
                // would be a share of nothing.
                .width(IntrinsicSize.Max)
                .indication(interaction, ripple())
                // A circle at the end of a pill leaves the same room on all its sides.
                .padding(start = if (person != null) (FinoraSize.pill - Dimens.Input.PillPerson) / 2 else FinoraSpacing.md, end = if (showClear) 0.dp else FinoraSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (person != null) {
                if (leftOut) Avatar(person.copy(color = scheme.onSurfaceVariant), Modifier.alpha(FinoraAlpha.MUTED), Dimens.Input.PillPerson)
                else Avatar(person, size = Dimens.Input.PillPerson)
                Spacer(Modifier.width(FinoraSpacing.sm))
            } else if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, tint = content, modifier = Modifier.size(IconSize.Small))
                Spacer(Modifier.width(FinoraSpacing.xs))
            }
            Text(label, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelMedium, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (value != null) {
                Spacer(Modifier.width(FinoraSpacing.xs))
                Text(value, style = MaterialTheme.typography.labelMedium, color = content, maxLines = 1)
            }
            if (trailingIcon != null) {
                Spacer(Modifier.width(FinoraSpacing.xs))
                Icon(trailingIcon, contentDescription = null, tint = content, modifier = Modifier.size(IconSize.Small))
            }
            if (showClear) Spacer(Modifier.width(FinoraSize.touch))
        }
        if (onClear != null && showClear) {
            val clearInteraction = remember { MutableInteractionSource() }
            // 48dp inert target; press scale and ripple are drawn on the 32dp circle inside the pill.
            Box(
                Modifier.align(Alignment.CenterEnd).size(FinoraSize.touch)
                    .clickable(interactionSource = clearInteraction, indication = null, role = Role.Button, onClick = onClear),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(FinoraSize.pill).pressScale(clearInteraction).clip(CircleShape).indication(clearInteraction, ripple()),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.Close, contentDescription = stringResource(R.string.filter_clear), tint = content, modifier = Modifier.size(IconSize.Small))
                }
            }
        }
    }
}

/** Round dots along the edge of a pill. */
private fun Modifier.dottedOutline(color: Color): Modifier = drawWithCache {
    val dot = Dots.Outline.Dot.toPx()
    val radius = CornerRadius(size.height / 2 - dot)
    val edge = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size).deflate(dot), radius)) }
    val length = PathMeasure().apply { setPath(edge, forceClosed = true) }.length
    // As many as fit, evenly: no seam where the outline closes.
    val step = length / (length / Dots.Outline.Step.toPx()).roundToInt().coerceAtLeast(1)
    val dots = Stroke(dot, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0f, step)))
    onDrawBehind { drawPath(edge, color, style = dots) }
}
