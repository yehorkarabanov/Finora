package com.yehor.finora.designsystem.component.sheet

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.gesture.rubberBand
import com.yehor.finora.designsystem.gesture.rubberBandInverse
import com.yehor.finora.designsystem.gesture.rubberBandSlope
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Dragged down this far, the sheet closes when let go. */
private val DragDismissDistance = 80.dp

/** A downward fling at least this fast (per second) dismisses from anywhere. In dp, so it feels the same on any screen. */
private val DragDismissVelocity = 440.dp

/** Let go while pushing back up at least this fast (per second) and the sheet stays, even below [DragDismissDistance]. */
private val DragKeepVelocity = 100.dp

/** How far the sheet can be pulled above its resting place: a rubber-band limit, not a hard stop. */
private val OverscrollLimit = 32.dp

/** A sheet dismissed by a slow drag still leaves at least this fast (per second), so it never crawls off. */
private val MinFlyOutVelocity = 720.dp

/**
 * Whether a drag released at [offset] px below rest, moving at [velocity] px/s (down is positive), dismisses the
 * sheet: a fast downward fling always does; otherwise past [dismissDistance], unless the finger was pushing the
 * sheet back up faster than [keepVelocity] (the user changed their mind).
 */
internal fun sheetDragDismisses(
    offset: Float,
    velocity: Float,
    dismissDistance: Float,
    dismissVelocity: Float,
    keepVelocity: Float,
): Boolean = velocity > dismissVelocity || (offset > dismissDistance && velocity > -keepVelocity)

/**
 * The drag of a [DetailsSheet], or of the paper that stands in its place: where it is, so what is behind can come back as it goes down.
 * Hoist one when the scrim and the sheet live side by side; [reset] it each time the sheet opens.
 */
@Stable
class SheetDragState {
    // A 0.5px threshold: the fly-out ends once nothing more moves on screen, without a long sub-pixel tail.
    internal val offset = Animatable(0f, visibilityThreshold = 0.5f)

    /** The finger's travel past the resting place; above it the sheet moves less ([rubberBand]). */
    internal var travel = 0f
    internal var heightPx by mutableFloatStateOf(0f)

    /** How far the sheet is dragged toward closed: 0 at rest, 1 off screen. */
    val dismissFraction: Float
        get() = if (heightPx > 0f) (offset.value / heightPx).coerceIn(0f, 1f) else 0f

    /** Puts the sheet back at rest, at once (call when it opens again). */
    suspend fun reset() {
        travel = 0f
        offset.snapTo(0f)
    }
}

@Composable
fun rememberSheetDragState(): SheetDragState = remember { SheetDragState() }

/** What makes a surface follow the finger: [handle] for its bare parts, [content] for what scrolls inside it. */
internal class SheetDragger(val handle: Modifier, val content: NestedScrollConnection)

/**
 * The drag that puts a sheet away. It follows the finger 1:1 down and with rubber-band resistance up ([OverscrollLimit]).
 * Let go, it either asks [confirmDismiss], flies off and calls [onDismiss], or springs back.
 */
@Composable
internal fun rememberSheetDragger(drag: SheetDragState, confirmDismiss: () -> Boolean, onDismiss: () -> Unit): SheetDragger {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val reduceMotionDrag = rememberReduceMotion()
    val dismissDistance = with(density) { DragDismissDistance.toPx() }
    val dismissVelocity = with(density) { DragDismissVelocity.toPx() }
    val keepVelocity = with(density) { DragKeepVelocity.toPx() }
    val minFlyOutVelocity = with(density) { MinFlyOutVelocity.toPx() }
    val overscrollLimit = with(density) { OverscrollLimit.toPx() }
    // The one pending position write of the drag. A write still queued when the finger lifts would otherwise
    // run after the release animation starts and cancel it (Animatable's mutex), freezing the sheet mid-way.
    val snapJob = remember { arrayOfNulls<Job>(1) }
    fun place(travel: Float): Float =
        if (travel >= 0f) travel else rubberBand(travel, overscrollLimit)

    suspend fun springBack(velocity: Float) {
        // Above rest the sheet moves slower than the finger: hand over the sheet's own velocity.
        val slope = if (drag.travel < 0f) rubberBandSlope(drag.travel, overscrollLimit) else 1f
        drag.travel = 0f
        if (reduceMotionDrag) {
            drag.offset.snapTo(0f)
        } else {
            drag.offset.animateTo(0f, FinoraMotion.settle(), initialVelocity = velocity * slope)
        }
    }
    fun moveBy(delta: Float) {
        drag.travel += delta
        val target = place(drag.travel)
        snapJob[0]?.cancel()
        snapJob[0] = scope.launch(start = CoroutineStart.UNDISPATCHED) { drag.offset.snapTo(target) }
    }
    /** The finger let go at [velocity] px/s (down is positive): fly off and dismiss, or spring back. */
    suspend fun release(velocity: Float) {
        // Land the last finger position first, so nothing queued can cancel the release.
        snapJob[0]?.cancel()
        drag.offset.snapTo(place(drag.travel))
        val dismisses = sheetDragDismisses(
            offset = drag.offset.value,
            velocity = velocity,
            dismissDistance = dismissDistance,
            dismissVelocity = dismissVelocity,
            keepVelocity = keepVelocity,
        )
        if (dismisses && confirmDismiss()) {
            if (!reduceMotionDrag && drag.heightPx > 0f) {
                drag.offset.animateTo(
                    drag.heightPx,
                    FinoraMotion.settle(),
                    initialVelocity = velocity.coerceAtLeast(minFlyOutVelocity),
                )
            }
            onDismiss()
        } else {
            springBack(velocity)
        }
    }
    val dragState = rememberDraggableState { delta -> moveBy(delta) }
    val handle = Modifier.draggable(
        state = dragState,
        orientation = Orientation.Vertical,
        // Grabbed mid-animation: stop it and carry on from where the sheet is.
        onDragStarted = {
            drag.offset.stop()
            val at = drag.offset.value
            drag.travel = if (at >= 0f) at else rubberBandInverse(at, overscrollLimit)
        },
        onDragStopped = { velocity -> release(velocity) },
    )
    // Pulling down on content already scrolled to its top drags the sheet, the usual way to close a sheet; pushing
    // back up lifts the sheet to rest before the content scrolls again. A content fling never dismisses on its own.
    val contentDrag = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput || available.y >= 0f || drag.travel <= 0f) return Offset.Zero
            val used = maxOf(available.y, -drag.travel)
            moveBy(used)
            return Offset(0f, used)
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
            moveBy(available.y)
            return Offset(0f, available.y)
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (drag.travel == 0f && drag.offset.value == 0f) return Velocity.Zero
            release(available.y)
            return available
        }
    }
    return SheetDragger(handle, contentDrag)
}
