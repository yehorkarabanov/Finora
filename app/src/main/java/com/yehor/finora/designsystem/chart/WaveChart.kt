package com.yehor.finora.designsystem.chart

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.finora.chart.SmoothWave
import com.yehor.finora.designsystem.nothing.chart.DotBoard
import com.yehor.finora.designsystem.nothing.chart.DotColumns
import com.yehor.finora.designsystem.nothing.chart.DotThread
import com.yehor.finora.designsystem.nothing.chart.board
import com.yehor.finora.designsystem.theme.ChartLook
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pan/zoom callbacks for the wave chart. [onPan] gets the horizontal finger movement as a fraction of the
 * chart width, positive = towards later dates (finger moving left). [onZoom] gets the pinch factor of one
 * step (> 1 spreads the fingers) and the pinch centre as a fraction of the width. [onGestureEnd] follows
 * the release of a pan or pinch, with the pan's release velocity in widths per second (positive = towards later
 * dates; 0 after a pinch), so the caller can carry the pan on. [canPan] says whether the chart can move towards
 * later dates (`forward`) or earlier ones: a one-finger drag it cannot follow is left to the parent (the tab swipe).
 */
data class WaveGestures(
    val onPan: (deltaFraction: Float) -> Unit,
    val onZoom: (scale: Float, focusFraction: Float) -> Unit,
    val onGestureEnd: (velocityFraction: Float) -> Unit,
    val canPan: (forward: Boolean) -> Boolean = { true },
)

/** What the values of a chart are, where a style draws them differently. */
enum class ChartValues {
    /** How much there is: a line, or a board. */
    Balance,

    /** How much went out in every bucket; the largest is marked where they are columns. */
    Spending,

    /** How much came in in every bucket. */
    Income,
}

/**
 * Area chart of money over time. Tap or hold-and-drag scrubs to the nearest index ([onSelect]); tapping the
 * selected index again clears it. [sparkline] draws only a 2dp line (no glow, fill, live point, scrub
 * or bubble). With [gestures], a plain horizontal drag pans and two fingers pinch; vertical drags stay
 * with the parent scroll, and values that change while (or right after) the fingers move redraw at once
 * instead of replaying the draw-in. [slide] shifts the drawing (not the touch area) sideways by that
 * fraction of the width, read every frame, so a caller can move the wave with the fingers between
 * data updates. The live point breathes only while [live] (e.g. only on a pager's settled page), so an
 * idle or off-screen chart stops asking for frames.
 *
 * In a style with [ChartLook.Dots] it is a board of dots, for money per bucket ([kind]) columns of them, and [sparkline] a
 * dotted thread: no [compare], nothing breathes.
 */
@Composable
fun WaveChart(
    values: List<Long?>,
    modifier: Modifier = Modifier,
    compare: List<Long?>? = null,
    zeroLine: Boolean = false,
    selectedIndex: Int? = null,
    onSelect: (Int?) -> Unit = {},
    label: (Int) -> String,
    gestures: WaveGestures? = null,
    sparkline: Boolean = false,
    color: Color? = null,
    slide: (() -> Float)? = null,
    live: Boolean = true,
    /** Uptime of the caller's last move of the window without the fingers (a pan's glide): counts as a gesture step. */
    movedAt: () -> Long = { Long.MIN_VALUE / 2 },
    kind: ChartValues = ChartValues.Balance,
) {
    when (LocalFinoraStyle.current.charts) {
        ChartLook.Smooth -> SmoothWave(
            values, modifier, compare, zeroLine, selectedIndex, onSelect, label, gestures, sparkline, color, slide, live, movedAt,
        )
        ChartLook.Dots -> when {
            sparkline -> DotThread(values, modifier, color, movedAt)
            kind == ChartValues.Balance -> DotBoard(values, modifier, zeroLine, selectedIndex, onSelect, label, gestures, color, slide, movedAt)
            else -> DotColumns(values, modifier, kind == ChartValues.Spending, selectedIndex, onSelect, label, gestures, slide, movedAt)
        }
    }
}

/** The height a chart needs in this style: a board of dots needs more than a line to tell values apart. */
@Composable
fun chartHeight(smooth: Dp, dots: Dp): Dp = when (LocalFinoraStyle.current.charts) {
    ChartLook.Smooth -> smooth
    ChartLook.Dots -> dots
}

/**
 * Touches of a chart: a tap or a hold-and-drag picks the nearest index with a value, a tap on the picked one clears it;
 * [gestures] add pan and zoom. [onGestureStep] hears each pan or pinch step, [onScrub] the start and the end of a hold.
 */
@Composable
internal fun Modifier.waveTouch(
    values: List<Long?>,
    selectedIndex: Int?,
    onSelect: (Int?) -> Unit,
    gestures: WaveGestures?,
    onGestureStep: () -> Unit,
    onScrub: (Boolean) -> Unit,
): Modifier {
    val currentValues by rememberUpdatedState(values)
    val currentSelected by rememberUpdatedState(selectedIndex)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentGestures by rememberUpdatedState(gestures)
    val currentOnStep by rememberUpdatedState(onGestureStep)
    val currentOnScrub by rememberUpdatedState(onScrub)
    val panZoom = if (gestures == null) {
        Modifier
    } else {
        Modifier.pointerInput(Unit) { panZoomGestures(gestures = { currentGestures }, onStep = { currentOnStep() }) }
    }
    // Pan/zoom is outside the scrub handlers: they see each event first, so a long-press scrub consumes
    // its drag before the pan handler could claim it.
    return this
        .then(panZoom)
        .pointerInput(Unit) {
            detectTapGestures { offset ->
                val i = nearestIndex(currentValues, offset.x, this.size.width.toFloat())
                currentOnSelect(if (i != null && i == currentSelected) null else i)
            }
        }
        .pointerInput(Unit) {
            // Hold, then drag: vertical drags before the long press stay with the parent scroll.
            detectDragGesturesAfterLongPress(
                onDragStart = { offset ->
                    currentOnScrub(true)
                    nearestIndex(
                        currentValues,
                        offset.x,
                        this.size.width.toFloat()
                    )?.let { currentOnSelect(it) }
                },
                onDrag = { change, _ ->
                    nearestIndex(currentValues, change.position.x, this.size.width.toFloat())
                        ?.let { currentOnSelect(it) }
                    change.consume()
                },
                onDragEnd = { currentOnScrub(false) },
                onDragCancel = { currentOnScrub(false) },
            )
        }
}

/**
 * One-finger horizontal drag pans, two fingers pinch (and pan by their centroid). A single finger is
 * only claimed once it has moved past touch slop mostly sideways and before the long-press timeout, so
 * vertical drags scroll the page and hold-then-drag stays a scrub.
 */
private suspend fun PointerInputScope.panZoomGestures(gestures: () -> WaveGestures?, onStep: () -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val slop = viewConfiguration.touchSlop
        val longPress = viewConfiguration.longPressTimeoutMillis
        var claimed = false
        var pinched = false
        var dx = 0f
        var dy = 0f
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        // finally: a claimed gesture that is cancelled (the chart leaves composition) still ends.
        try {
            while (true) {
                val event = awaitPointerEvent()
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) break
                val width = size.width.toFloat().coerceAtLeast(1f)
                if (pressed.size >= 2) {
                    if (!claimed && event.changes.any { it.isConsumed }) break
                    claimed = true
                    pinched = true
                    val zoom = event.calculateZoom()
                    val pan = event.calculatePan()
                    val centroid = event.calculateCentroid(useCurrent = true)
                    val g = gestures()
                    if (g != null) {
                        if (zoom != 1f) g.onZoom(zoom, (centroid.x / width).coerceIn(0f, 1f))
                        if (pan.x != 0f) g.onPan(-pan.x / width)
                        onStep()
                    }
                    event.changes.forEach { if (it.positionChange() != Offset.Zero) it.consume() }
                    continue
                }
                val change = pressed.first()
                if (!claimed) {
                    // A scrub (long press) or the parent scroll already owns this drag.
                    if (change.isConsumed) break
                    if (change.uptimeMillis - down.uptimeMillis > longPress) break
                    val delta = change.positionChange()
                    dx += delta.x
                    dy += delta.y
                    if (abs(dx) > slop && abs(dx) > abs(dy)) {
                        // Nothing to show that way (today's edge): leave the drag to the parent, which can swipe tabs.
                        if (gestures()?.canPan(dx < 0f) == false) break
                        claimed = true
                    } else if (abs(dy) > slop) {
                        break
                    } else {
                        continue
                    }
                }
                tracker.addPosition(change.uptimeMillis, change.position)
                val delta = change.positionChange()
                if (delta.x != 0f) {
                    gestures()?.onPan(-delta.x / width)
                    onStep()
                }
                change.consume()
            }
        } finally {
            if (claimed) {
                onStep()
                val width = size.width.toFloat().coerceAtLeast(1f)
                // A pinch ends where the fingers left it; a one-finger pan hands its velocity on.
                val velocity = if (pinched) 0f else -tracker.calculateVelocity().x / width
                gestures()?.onGestureEnd(velocity)
            }
        }
    }
}

private fun nearestIndex(values: List<Long?>, x: Float, width: Float): Int? {
    if (values.isEmpty() || width <= 0f) return null
    val raw = if (values.size == 1) 0 else (x / width * (values.size - 1)).roundToInt().coerceIn(0, values.size - 1)
    return values.indices.filter { values[it] != null }.minByOrNull { abs(it - raw) }
}
