package com.yehor.finora.designsystem.component.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.BarLook
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.nothing.CircleBar
import kotlin.math.floor
import kotlinx.coroutines.delay

/** Something that can be done from the bar while its tab is held. One that is not [enabled] is dimmed and cannot be picked. */
class BarAction(val label: String, val icon: ImageVector, val enabled: Boolean = true, val onPick: () -> Unit)

/** Whether a held tab raises its [NavBarItem.actions]; the bar without them does one thing for each tab. */
@Suppress("UnusedReceiverParameter")
val MaterialTheme.barRaisesActions: Boolean
    @Composable
    @ReadOnlyComposable
    get() = LocalFinoraStyle.current.bar is BarLook.Circles

/** One action with half of the gaps around it. */
private val ActionRow = CircleBar.Circle + FinoraSpacing.sm

/** Which action is under the [finger]: the lowest is 0. [origin] is the middle of the upper edge of the held tab's circle. */
internal fun pickedAction(finger: Offset, origin: Offset, count: Int, density: Density): Int? = with(density) {
    val x = finger.x - origin.x
    val circle = CircleBar.Circle.toPx() / 2
    if (x < -circle - CircleBar.PickLeft.toPx() || x > circle + CircleBar.WordRoom.toPx() + CircleBar.PickRight.toPx()) return null
    val up = origin.y - finger.y - FinoraSpacing.sm.toPx() / 2
    floor(up / ActionRow.toPx()).toInt().takeIf { up >= 0f && it < count }
}

/** Which tab is held, and which of its actions the finger is on. */
@Stable
internal class BarHold {
    var tab by mutableStateOf<Int?>(null)
        private set
    var picked by mutableStateOf<Int?>(null)
    private val motion = Animatable(0f)

    /** From nothing held (0) to a page that has gone behind the actions (1). Read it only while drawing. */
    val part: Float get() = motion.value

    fun begin(index: Int) {
        picked = null
        tab = index
    }

    fun end() {
        tab = null
        picked = null
    }

    suspend fun follow(held: Boolean, reduceMotion: Boolean) {
        val target = if (held) 1f else 0f
        if (reduceMotion) motion.snapTo(target) else motion.animateTo(target, FinoraMotion.fade())
    }
}

/**
 * Holding this tab raises its [actions]; the finger slides to one and lets go there. Lifted anywhere else, or with a second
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
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            state.fold.unfold()
            state.hold.begin(index)
            var picked: Int? = null
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val finger = event.changes.firstOrNull { it.id == down.id }
                    // The system took the touch away: such a lift comes consumed.
                    val alone = finger != null && !finger.isConsumed && event.changes.count { it.pressed } <= 1
                    val lets = finger?.pressed != true
                    // The tab itself must not take the lift for a tap.
                    event.changes.forEach { it.consume() }
                    val over = finger?.takeIf { alone }?.let { pickedAction(it.position, Offset(size.width / 2f, 0f), latest.size, this@pointerInput) }?.takeIf { latest[it].enabled }
                    if (over != picked) {
                        picked = over
                        state.hold.picked = over
                        if (over != null) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                } while (alone && !lets)
            } finally {
                state.hold.end()
            }
            picked?.let { latest[it].onPick() }
            // A second finger ended it while the first is still down.
            while (currentEvent.changes.any { it.pressed }) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
}

/** The [actions] of a held tab over it, the first one nearest. They stand outside of the tab and take no touches: the finger that holds it picks. */
@Composable
internal fun RisenActions(actions: List<BarAction>, held: Boolean, picked: Int?, look: BarLook.Circles) {
    Column(
        Modifier
            .clearAndSetSemantics {}
            .layout { measurable, constraints ->
                val all = measurable.measure(Constraints())
                layout(0, 0) { all.place(constraints.maxWidth / 2 - CircleBar.Circle.roundToPx() / 2, -FinoraSpacing.sm.roundToPx() - all.height) }
            },
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
    ) {
        actions.indices.reversed().forEach { index -> RisenAction(actions[index], index, held, index == picked, look) }
    }
}

@Composable
private fun RisenAction(action: BarAction, index: Int, held: Boolean, picked: Boolean, look: BarLook.Circles) {
    val scheme = MaterialTheme.colorScheme
    val reduce = rememberReduceMotion()
    val rise = remember { Animatable(0f) }
    val shown = remember { Animatable(0f) }
    LaunchedEffect(held) {
        if (reduce) {
            rise.snapTo(if (held) 1f else 0f)
            shown.snapTo(if (held) 1f else 0f)
        } else if (held) {
            rise.snapTo(0f)
            delay(index * FinoraMotion.BAR_ACTION_STEP_MS)
            rise.animateTo(1f, FinoraMotion.barPill())
        }
    }
    LaunchedEffect(held) {
        if (reduce) return@LaunchedEffect
        if (held) delay(index * FinoraMotion.BAR_ACTION_STEP_MS)
        shown.animateTo(if (held) 1f else 0f, FinoraMotion.reducedFade())
    }
    val spec = if (reduce) snap() else FinoraMotion.reducedFade<Color>()
    val fill = animateColorAsState(if (picked) scheme.onBackground else look.glass, spec, label = "actionFill")
    val icon by animateColorAsState(if (picked) scheme.background else scheme.onBackground, spec, label = "actionIcon")
    Row(
        Modifier.graphicsLayer {
            translationY = (1f - rise.value) * CircleBar.ActionRise.toPx()
            val scale = CircleBar.ACTION_FROM_SCALE + (1f - CircleBar.ACTION_FROM_SCALE) * rise.value
            scaleX = scale
            scaleY = scale
            alpha = shown.value * if (action.enabled) 1f else FinoraAlpha.DISABLED
            // Out of the middle of its circle.
            transformOrigin = TransformOrigin(CircleBar.Circle.toPx() / 2 / size.width.coerceAtLeast(1f), 0.5f)
        },
        Arrangement.spacedBy(FinoraSpacing.md),
        Alignment.CenterVertically,
    ) {
        Box(Modifier.size(CircleBar.Circle).clip(CircleShape).barGlass(look) { fill.value }, contentAlignment = Alignment.Center) {
            Icon(action.icon, contentDescription = null, Modifier.size(CircleBar.Icon), tint = icon)
        }
        Text(action.label, style = MaterialTheme.typography.titleSmall, color = scheme.onBackground, maxLines = 1)
    }
}
