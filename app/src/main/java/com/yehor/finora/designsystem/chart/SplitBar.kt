package com.yehor.finora.designsystem.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.theme.ChartLook
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

/** Horizontal bar split into rounded segments sized by normalised weight, 4dp gaps between; or a hundred dots, as high as they need. */
@Composable
fun SplitBar(
    parts: List<Pair<Float, Color>>,
    modifier: Modifier = Modifier,
    height: Dp = Dimens.Chart.SplitHeight,
) {
    SplitBar(parts = { parts }, modifier = modifier, height = height)
}

/**
 * [SplitBar] whose [parts] are read only while drawing, so animated weights redraw the bar without
 * recomposing it.
 */
@Composable
fun SplitBar(
    parts: () -> List<Pair<Float, Color>>,
    modifier: Modifier = Modifier,
    height: Dp = Dimens.Chart.SplitHeight,
) {
    when (LocalFinoraStyle.current.charts) {
        ChartLook.Smooth -> RoundedSplitBar(parts, modifier, height)
        ChartLook.Dots -> HundredDots(parts, modifier)
    }
}

@Composable
private fun RoundedSplitBar(parts: () -> List<Pair<Float, Color>>, modifier: Modifier, height: Dp) {
    Canvas(modifier.fillMaxWidth().height(height)) {
        val visible = parts().filter { it.first > 0f }
        val total = visible.sumOf { it.first.toDouble() }.toFloat()
        if (visible.isEmpty() || total <= 0f) return@Canvas
        val gap = FinoraSpacing.xs.toPx()
        val usable = (size.width - gap * (visible.size - 1)).coerceAtLeast(0f)
        val radius = CornerRadius(size.height / 2f)
        var x = 0f
        visible.forEach { (weight, color) ->
            val w = usable * weight / total
            drawRoundRect(color, Offset(x, 0f), Size(w, size.height), radius)
            x += w + gap
        }
    }
}
