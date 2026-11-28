package com.yehor.finora.ui.analytics

import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sign

/** Horizontal travel that steps the Statistics period by one. */
internal val PeriodSwipeThreshold = 48.dp

/**
 * -1 (previous period), 0 or +1 (next) for a finished horizontal drag on the period title. A drag of at least
 * [thresholdPx] decides by its direction, a shorter one only when it ended as a fling of at least
 * [minFlingVelocityPx]. A finger moving left (negative) goes forward, like the tab swipe; forward is 0 when
 * [canShiftForward] is false.
 */
internal fun periodSwipeStep(
    dragPx: Float,
    velocityPx: Float,
    thresholdPx: Float,
    minFlingVelocityPx: Float,
    canShiftForward: Boolean,
): Int {
    val step = when {
        abs(dragPx) >= thresholdPx -> -sign(dragPx).toInt()
        abs(velocityPx) >= minFlingVelocityPx -> -sign(velocityPx).toInt()
        else -> 0
    }
    return if (step > 0 && !canShiftForward) 0 else step
}
