package com.yehor.finora.ui.navigation

import android.view.ViewConfiguration
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import kotlin.math.abs

/** Direction of a tab swipe: [PREVIOUS] moves left in bar order, [NEXT] moves right. */
enum class SwipeDirection { PREVIOUS, NEXT }

/** A horizontal drag must cover this fraction of the container width to count as a swipe. */
internal const val TAB_SWIPE_DISTANCE_FRACTION = 0.25f

/**
 * Decides whether a finished drag is a tab swipe.
 *
 * A gesture counts when it is mainly horizontal ([abs] of `dx` greater than `dy`) and either
 * covers at least [TAB_SWIPE_DISTANCE_FRACTION] of [width], or is a fling at least
 * [minFlingVelocity] px/s in the drag direction. Returns `null` otherwise.
 * `dx < 0` (finger moved left) is [SwipeDirection.NEXT].
 *
 * Spec rule: distance or fling, horizontal dominant. Thresholds may be tuned after device testing.
 *
 * @param dx total horizontal drag in px
 * @param dy total vertical drag in px
 * @param velocityX horizontal fling velocity in px/s
 * @param width container width in px; a non-positive width never produces a distance swipe
 * @param minFlingVelocity minimum fling speed in px/s
 */
internal fun swipeDecision(
    dx: Float,
    dy: Float,
    velocityX: Float,
    width: Float,
    minFlingVelocity: Float,
): SwipeDirection? {
    if (abs(dx) <= abs(dy)) return null
    val byDistance = width > 0f && abs(dx) >= width * TAB_SWIPE_DISTANCE_FRACTION
    val byFling = abs(velocityX) >= minFlingVelocity && (velocityX < 0f) == (dx < 0f)
    if (!byDistance && !byFling) return null
    return if (dx < 0f) SwipeDirection.NEXT else SwipeDirection.PREVIOUS
}

/** The tab one step away in [direction], in bar order, or `null` at either end (no wrap). */
fun Tab.neighbour(direction: SwipeDirection): Tab? {
    val offset = if (direction == SwipeDirection.NEXT) 1 else -1
    return Tab.entries.getOrNull(ordinal + offset)
}

/**
 * Calls [onNext] or [onPrevious] when a one-finger drag over this element ends as a tab swipe
 * ([swipeDecision] against this element's width). Does nothing while [enabled] is false.
 *
 * Children see each event first. Until the drag claims the gesture, it is abandoned as soon as
 * any change is consumed, so a child that handles a horizontal drag itself (a scrolling row, a
 * pager, a title swipe) must consume its move changes, which the standard scroll and drag
 * detectors do. A consumed down alone (a clickable child) does not block the swipe.
 *
 * Claim: once the finger has moved more than the touch slop horizontally, and more horizontally
 * than vertically, with nothing consumed so far, this modifier owns the gesture and consumes the
 * finger's moves from then on. That cancels a clickable child's tap, so swiping across a
 * clickable row switches tabs instead of clicking it. A child that passes its own slop on the
 * same event still consumes first and keeps the drag. Before the claim nothing is consumed, so
 * taps and vertical drags are untouched.
 *
 * Acts on release only; a second finger or a cancelled gesture does nothing.
 */
fun Modifier.tabSwipe(onPrevious: () -> Unit, onNext: () -> Unit, enabled: Boolean): Modifier = composed {
    val context = LocalContext.current
    val minFling = remember(context) {
        ViewConfiguration.get(context).scaledMinimumFlingVelocity.toFloat()
    }
    val currentOnPrevious by rememberUpdatedState(onPrevious)
    val currentOnNext by rememberUpdatedState(onNext)
    pointerInput(enabled) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            var claimed = false
            while (true) {
                // A cancelled gesture arrives as an up that is already consumed before any child
                // sees it; a child's own up.consume() only happens later, in the Main pass.
                val initial = awaitPointerEvent(PointerEventPass.Initial)
                if (initial.changes.any { it.id == down.id && !it.pressed && it.isConsumed }) {
                    return@awaitEachGesture
                }
                val event = awaitPointerEvent()
                if (event.changes.count { it.pressed } > 1) return@awaitEachGesture
                val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                if (!claimed && event.changes.any { it.isConsumed }) return@awaitEachGesture
                tracker.addPosition(change.uptimeMillis, change.position)
                val drag = change.position - down.position
                if (!change.pressed) {
                    when (
                        swipeDecision(
                            dx = drag.x,
                            dy = drag.y,
                            velocityX = tracker.calculateVelocity().x,
                            width = size.width.toFloat(),
                            minFlingVelocity = minFling,
                        )
                    ) {
                        SwipeDirection.NEXT -> currentOnNext()
                        SwipeDirection.PREVIOUS -> currentOnPrevious()
                        null -> Unit
                    }
                    return@awaitEachGesture
                }
                if (!claimed) {
                    claimed = abs(drag.x) > viewConfiguration.touchSlop && abs(drag.x) > abs(drag.y)
                }
                if (claimed) change.consume()
            }
        }
    }
}
