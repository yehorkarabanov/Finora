package com.yehor.finora.ui.navigation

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
