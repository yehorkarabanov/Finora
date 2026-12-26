package com.yehor.finora.designsystem.chart

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.hairline

/** Data that arrives this soon after a pan/pinch step is following the fingers: no draw-in. */
private const val GESTURE_SETTLE_MS = 1_000L

/** Draw-in progress to start from: 1f (fully drawn) when it is skipped or these values were already drawn. */
internal fun drawInStart(instant: Boolean, following: Boolean, lastDrawnKey: Int?, valuesKey: Int): Float =
    if (instant || following || lastDrawnKey == valuesKey) 1f else 0f

/** How much of a chart is drawn, from the left. */
internal class DrawIn(start: Float) {
    val progress = Animatable(start)

    /** Uptime of the last pan/pinch step: data arriving for a moving window must not replay the draw-in. */
    var lastGestureAt = Long.MIN_VALUE / 2
        private set

    fun onGestureStep() {
        lastGestureAt = SystemClock.uptimeMillis()
    }
}

/** Draws [values] in once: not when they come back (tab return), nor when they follow the fingers or the caller's glide. */
@Composable
internal fun rememberDrawIn(values: List<Long?>, instant: Boolean, movedAt: () -> Long): DrawIn {
    // Key of the values already drawn in: the same values coming back (tab return) do not draw in again.
    val lastDrawn = rememberSaveable { mutableStateOf<Int?>(null) }
    val valuesKey = values.hashCode()
    val drawIn = remember { DrawIn(drawInStart(instant, false, lastDrawn.value, valuesKey)) }
    LaunchedEffect(values) {
        // Fingers or the caller's glide moved the window lately: new values follow it, they do not draw in again.
        val following = SystemClock.uptimeMillis() - maxOf(drawIn.lastGestureAt, movedAt()) < GESTURE_SETTLE_MS
        val start = drawInStart(instant, following, lastDrawn.value, valuesKey)
        drawIn.progress.snapTo(start)
        if (start == 0f) drawIn.progress.animateTo(1f, FinoraMotion.chartDraw())
        lastDrawn.value = valuesKey
    }
    return drawIn
}

/** Day and amount of the picked point, at the top of the chart; [left] places it by its own width, px. */
@Composable
internal fun ChartBubble(text: String, modifier: Modifier = Modifier, left: (width: Int) -> Int) {
    val scheme = MaterialTheme.colorScheme
    val shape = FinoraShape.md
    Text(
        text,
        style = MaterialTheme.typography.labelLarge.copy(fontFamily = LocalFinoraStyle.current.type.numbers, fontFeatureSettings = "tnum"),
        color = scheme.onSurface,
        modifier = modifier
            .layout { measurable, constraints ->
                val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                layout(p.width, p.height) { p.place(left(p.width), 0) }
            }
            .background(scheme.surfaceContainerHighest, shape)
            .border(hairline(), shape)
            .padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.xs),
    )
}
