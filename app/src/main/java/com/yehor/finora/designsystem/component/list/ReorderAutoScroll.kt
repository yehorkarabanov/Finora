package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first

/** Depth of the zones at the top and bottom of the host's visible window that scroll it. */
internal val AUTO_SCROLL_EDGE = 64.dp

/** Scroll speed per second at the zone's outer edge (and beyond). */
internal val AUTO_SCROLL_MAX_SPEED = 1200.dp

/** Longest frame step the scroll uses, so a dropped frame can't produce one huge jump. */
private const val MAX_FRAME_NANOS = 50_000_000L

/**
 * Signed scroll speed in px/s for a lifted row whose centre is at [probe], in a window
 * `top..bottom` with zones [edgePx] deep: negative scrolls back (towards the top), positive
 * forward. Linear from 0 at a zone's inner edge to [maxSpeedPx] at its outer edge, capped
 * beyond it; 0 outside the zones. When the zones overlap (a short window) the top one wins.
 */
internal fun autoScrollSpeed(probe: Float, top: Float, bottom: Float, edgePx: Float, maxSpeedPx: Float): Float {
    val intoTop = top + edgePx - probe
    if (intoTop > 0f) return -maxSpeedPx * minOf(1f, intoTop / edgePx)
    val intoBottom = probe - (bottom - edgePx)
    if (intoBottom > 0f) return maxSpeedPx * minOf(1f, intoBottom / edgePx)
    return 0f
}

/**
 * The lazy list's own layout node above these coordinates: the innermost ancestor sized like its
 * [viewport] (`LazyListLayoutInfo.viewportSize` is the list's layout size, paddings included).
 * It matches the nearest ancestor of exactly that size, so a node between the column and the list
 * with the viewport's size (e.g. an item using `fillParentMaxSize`) would be taken for the list.
 */
internal fun LayoutCoordinates.findLazyListHost(viewport: IntSize): LayoutCoordinates? {
    var node = parentLayoutCoordinates
    while (node != null) {
        if (node.size == viewport) return node
        node = node.parentLayoutCoordinates
    }
    return null
}

/**
 * Scrolls [state] while the lifted row's centre ([probeInHost], in the list's layout coordinates,
 * null when unknown) is inside an edge zone of the list's visible window (inside its content
 * paddings). Runs a frame loop only while it scrolls; it waits on snapshot state otherwise, so it
 * never scrolls past the ends nor keeps frames going. [onScrolled] gets each consumed distance.
 * Runs until cancelled (the drop).
 */
internal suspend fun autoScrollWhileLifted(
    state: LazyListState,
    edgePx: Float,
    maxSpeedPx: Float,
    probeInHost: () -> Float?,
    onScrolled: (Float) -> Unit,
) {
    fun speed(): Float {
        val info = state.layoutInfo
        if (info.orientation != Orientation.Vertical) return 0f
        val probe = probeInHost() ?: return 0f
        val top = info.beforeContentPadding.toFloat()
        val bottom = (info.viewportSize.height - info.afterContentPadding).toFloat()
        val speed = autoScrollSpeed(probe, top, bottom, edgePx, maxSpeedPx)
        return when {
            speed < 0f && !state.canScrollBackward -> 0f
            speed > 0f && !state.canScrollForward -> 0f
            else -> speed
        }
    }
    while (true) {
        snapshotFlow { speed() }.first { it != 0f }
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val speed = speed()
            if (speed == 0f) break
            val consumed = state.scrollBy(speed * minOf(now - last, MAX_FRAME_NANOS) / 1_000_000_000f)
            last = now
            if (consumed == 0f) {
                // Stuck though it claims it can scroll: wait for the finger to leave the zone.
                snapshotFlow { speed() }.first { it == 0f }
                break
            }
            onScrolled(consumed)
        }
    }
}
