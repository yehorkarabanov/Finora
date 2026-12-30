package com.yehor.finora.designsystem.component.list

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize

/** The selection mark of a [SelectableRow]. */
sealed interface RowControl {
    data object Check : RowControl
    data object Radio : RowControl
    data class TriState(val state: ToggleableState) : RowControl
    data object None : RowControl
}

/** How a [SelectableRow] looks and whether a tap changes the value. */
internal data class RowLook(val titleAlpha: Float, val controlAlpha: Float, val toggles: Boolean)

internal fun rowLook(enabled: Boolean, locked: Boolean): RowLook = when {
    !enabled -> RowLook(FinoraAlpha.DISABLED, FinoraAlpha.DISABLED, false)
    locked -> RowLook(1f, FinoraAlpha.DISABLED, false)
    else -> RowLook(1f, 1f, true)
}

/**
 * A [ListRow] with a selection [control] (checkbox, radio, tri-state or a check mark), at the end or
 * at the start ([controlAtStart], before the optional [icon]); [value] sits before the end control (an
 * amount, a button). The whole row is clickable. When
 * [enabled] is false or the row is [locked], a tap does not call [onClick]; it reveals
 * [disabledReason] under the row, and the reason then stays.
 * In a [PickerGroup] that has no card every control is a check mark at the end, a dash for a part, and nothing for what is not chosen.
 */
@Composable
fun SelectableRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    control: RowControl = RowControl.Check,
    controlAtStart: Boolean = false,
    icon: (@Composable () -> Unit)? = null,
    subtitle: String? = null,
    enabled: Boolean = true,
    locked: Boolean = false,
    disabledReason: String? = null,
    value: (@Composable () -> Unit)? = null,
    titleColor: Color = Color.Unspecified,
    subtitleColor: Color = Color.Unspecified,
    /** See [ListRow]. */
    below: (@Composable ColumnScope.() -> Unit)? = null,
    /** See [ListRow]. */
    titleStyle: TextStyle? = null,
    /** After the control: the arrow that opens what is under a bare row. */
    end: (@Composable () -> Unit)? = null,
) {
    val bare = LocalBareRows.current
    val part = (control as? RowControl.TriState)?.state == ToggleableState.Indeterminate
    val controlFirst = controlAtStart && !bare
    val look = rowLook(enabled, locked)
    var reasonShown by rememberSaveable { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val reduceMotion = rememberReduceMotion()
    val role = if (control == RowControl.Radio) Role.RadioButton else Role.Checkbox
    // The row is dimmed as a whole; the control is dimmed relative to that, so its absolute alpha
    // is controlAlpha (titleAlpha is never zero).
    val controlAlpha = look.controlAlpha / look.titleAlpha
    // Width of the leading slot (0 when empty), so the reason lines up with the title.
    var leadingWidthPx by remember { mutableIntStateOf(0) }
    val hasLeading = controlFirst || icon != null
    val reasonStart = rowInset + if (hasLeading) with(LocalDensity.current) { leadingWidthPx.toDp() } + FinoraSpacing.md else 0.dp
    val controlSlot: @Composable () -> Unit = {
        Box(Modifier
            .size(if (bare) IconSize.Medium else IconSize.Default)
            .alpha(controlAlpha), Alignment.Center) { if (bare) PickMark((control as? RowControl.TriState)?.state ?: ToggleableState(selected)) else RowControlMark(control, selected) }
    }
    Column(modifier) {
        ListRow(
            icon = {
                if (controlFirst || icon != null) {
                    Row(
                        modifier = Modifier.onSizeChanged { leadingWidthPx = it.width },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
                    ) {
                        if (controlFirst) controlSlot()
                        icon?.invoke()
                    }
                }
            },
            title = title,
            subtitle = subtitle,
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
                ) {
                    value?.invoke()
                    if (!controlFirst) controlSlot()
                    end?.invoke()
                }
            },
            titleColor = titleColor.takeOrElse { pickInk(selected || part) },
            titleStyle = titleStyle,
            // A child is lighter than its parent until it is chosen.
            titleWeight = bareWeight(strong = titleStyle == null || selected || part),
            subtitleColor = subtitleColor,
            below = below,
            modifier = Modifier
                .alpha(look.titleAlpha)
                .pressScale(interaction, PressScale.ROW)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    role = role,
                ) {
                    if (look.toggles) onClick() else reasonShown = true
                }
                .semantics {
                    this.selected = selected
                    if (part) toggleableState = ToggleableState.Indeterminate
                    if (!look.toggles && disabledReason != null) stateDescription = disabledReason
                },
        )
        if (disabledReason != null) {
            AnimatedVisibility(
                visible = reasonShown && !look.toggles,
                enter = FinoraMotion.expandIn(reduceMotion),
                exit = FinoraMotion.collapseOut(reduceMotion),
            ) {
                Text(
                    disabledReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = reasonStart, end = rowInset, bottom = FinoraSpacing.md),
                )
            }
        }
    }
}

@Composable
private fun RowControlMark(control: RowControl, selected: Boolean) {
    when (control) {
        RowControl.Check -> Checkbox(checked = selected, onCheckedChange = null)
        RowControl.Radio -> RadioButton(selected = selected, onClick = null)
        is RowControl.TriState -> TriStateCheckbox(state = control.state, onClick = null)
        RowControl.None -> if (selected) {
            Icon(AppIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}
