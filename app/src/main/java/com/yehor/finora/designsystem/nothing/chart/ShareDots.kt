package com.yehor.finora.designsystem.nothing.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.yehor.finora.designsystem.theme.nothing.Dots
import kotlin.math.roundToInt

/** How many of [dots] show [fraction]: anything above nothing has at least one. */
internal fun shareDots(fraction: Float, dots: Int): Int =
    if (!(fraction > 0f) || dots <= 0) 0 else (fraction.coerceAtMost(1f) * dots).roundToInt().coerceAtLeast(1)

/** A row of dots over the whole width, [fraction] of them in [color]. [fraction] is read only while drawing. */
@Composable
internal fun ShareDots(fraction: () -> Float, color: Color, modifier: Modifier = Modifier) {
    val rest = MaterialTheme.colorScheme.onSurface
    Canvas(modifier.fillMaxWidth().height(Dots.Share.Dot * 2)) {
        val radius = Dots.Share.Dot.toPx()
        val gaps = ((size.width - 2 * radius) / Dots.Share.Step.toPx()).toInt().coerceAtLeast(0)
        // From edge to edge, so the rows of a list end on one line.
        val step = if (gaps == 0) 0f else (size.width - 2 * radius) / gaps
        val lit = shareDots(fraction(), gaps + 1)
        for (dot in 0..gaps) drawCircle(if (dot < lit) color else rest, radius, Offset(radius + dot * step, radius), if (dot < lit) 1f else Dots.Share.REST)
    }
}
