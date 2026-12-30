package com.yehor.finora.designsystem.nothing.bar

import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.style.TextOverflow
import com.yehor.finora.designsystem.component.navigation.BarAction
import com.yehor.finora.designsystem.component.navigation.BarState
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.nothing.CapsuleBar

/**
 * Holding this tab grows the menu of its [actions]; the finger slides up to one and lets go. Only its height counts. Lifted
 * on the tabs or over the top row, or with a second
 * finger down, or taken away by the system, nothing happens. A short tap is left to the tab.
 */
internal fun Modifier.holdForActions(index: Int, actions: List<BarAction>, state: BarState): Modifier = if (actions.isEmpty()) this else composed {
    val haptics by rememberUpdatedState(LocalHapticFeedback.current)
    val latest by rememberUpdatedState(actions)
    pointerInput(index, state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial)
            val lifted = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val finger = event.changes.firstOrNull { it.id == down.id }
                    val inside = finger != null && finger.position.x in 0f..size.width.toFloat() && finger.position.y in 0f..size.height.toFloat()
                    if (finger == null || !finger.pressed || !inside || event.changes.count { it.pressed } > 1) break
                }
            }
            if (lifted != null) return@awaitEachGesture
            if (!state.hold.begin(index)) {
                // Another tab or finger has the bar: this one does nothing until it is lifted, not even a tap.
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
                return@awaitEachGesture
            }
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            state.fold.unfold()
            var picked: Int? = null
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val finger = event.changes.firstOrNull { it.id == down.id }
                    // The system took the touch away: such a lift comes consumed.
                    val alone = finger != null && !finger.isConsumed && event.changes.count { it.pressed } <= 1 && state.hold.tab == index
                    val lets = finger?.pressed != true
                    // The tab itself must not take the lift for a tap.
                    event.changes.forEach { it.consume() }
                    // The finger may come before the rows are laid out; then they are as high as rows are at a usual text size.
                    val heights = state.hold.rowHeights.takeIf { it.size == latest.size } ?: IntArray(latest.size) { CapsuleBar.RowHeight.roundToPx() }
                    val over = finger?.takeIf { alone }?.let { pickedRow(-it.position.y, heights, FinoraSpacing.xs.roundToPx()) }?.takeIf { latest[it].enabled }
                    if (over != picked) {
                        picked = over
                        state.hold.picked = over
                        if (over != null) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                } while (alone && !lets)
            } finally {
                if (state.hold.tab == index) state.hold.end()
            }
            picked?.let { latest[it].onPick() }
            // A second finger ended it while the first is still down.
            while (currentEvent.changes.any { it.pressed }) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
}

/** Finds the drawn rows of the menu in tests; a screen reader has the actions on the tab. */
internal const val BAR_ROW_TAG = "barRow"

/**
 * The menu of a held tab: a row for each of [actions], the first one nearest. It takes no touches: the finger that holds
 * picks. In a window too low for them the rows give up their second lines, and then share what height there is.
 */
@Composable
internal fun HeldRows(actions: List<BarAction>, state: BarState) {
    SubcomposeLayout(Modifier.clearAndSetSemantics { testTag = BAR_ROW_TAG }) { constraints ->
        val gap = FinoraSpacing.xs.roundToPx()
        val gaps = gap * (actions.size - 1).coerceAtLeast(0)
        val width = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        fun measured(hints: Boolean, each: Constraints = width) = subcompose(hints to each.maxHeight) {
            actions.forEachIndexed { index, action -> HeldRow(action, hints, picked = state.hold.picked == index) }
        }.map { it.measure(each) }

        var rows = measured(hints = true)
        if (rows.sumOf { it.height } + gaps > constraints.maxHeight) rows = measured(hints = false)
        if (rows.sumOf { it.height } + gaps > constraints.maxHeight) {
            val share = ((constraints.maxHeight - gaps) / actions.size.coerceAtLeast(1)).coerceAtLeast(0)
            rows = measured(hints = false, width.copy(minHeight = share, maxHeight = share))
        }
        state.hold.rowHeights = IntArray(rows.size) { rows[it].height }
        layout(constraints.maxWidth, rows.sumOf { it.height } + gap * (rows.size - 1).coerceAtLeast(0)) {
            var y = 0
            rows.asReversed().forEach {
                it.place(0, y)
                y += it.height + gap
            }
        }
    }
}

@Composable
private fun HeldRow(action: BarAction, hints: Boolean, picked: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val spec = if (rememberReduceMotion()) snap() else FinoraMotion.reducedFade<Color>()
    val fill = animateColorAsState(if (picked) scheme.onBackground else scheme.onBackground.copy(alpha = 0f), spec, label = "rowFill")
    val ink by animateColorAsState(if (picked) scheme.background else scheme.onBackground, spec, label = "rowInk")
    val under by animateColorAsState(if (picked) scheme.background else scheme.onSurfaceVariant, spec, label = "rowHint")
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = CapsuleBar.RowHeight)
            .graphicsLayer { alpha = if (action.enabled) 1f else FinoraAlpha.DISABLED }
            .clip(PillShape)
            .drawBehind { drawRect(fill.value) }
            .padding(horizontal = FinoraSpacing.xl, vertical = FinoraSpacing.xs),
        Arrangement.spacedBy(FinoraSpacing.md),
        Alignment.CenterVertically,
    ) {
        Icon(action.icon, contentDescription = null, Modifier.size(CapsuleBar.Icon), tint = ink)
        Column {
            Text(action.label, style = MaterialTheme.typography.titleMedium, color = ink)
            if (hints && (action.hint != null || action.hintEnd != null)) {
                val small = MaterialTheme.typography.bodySmall
                Row {
                    action.hint?.let { Text(it, Modifier.weight(1f, fill = false), style = small, color = under, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    action.hintEnd?.let { Text(if (action.hint == null) it else " · $it", style = small, color = under, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
    }
}
