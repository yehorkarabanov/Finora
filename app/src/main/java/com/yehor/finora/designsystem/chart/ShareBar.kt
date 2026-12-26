package com.yehor.finora.designsystem.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.ChartLook
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.PillShape
import kotlin.math.roundToInt

/** Thickness of the rounded bar. */
private val BarHeight = 4.dp

/** Radius of a dot of the row. */
private val RowDot = 2.2.dp

/** Between the middles of two dots of the row. */
private val RowStep = 7.dp

/** The rest of the row shows through faintly. */
private const val REST_ALPHA = 0.12f

/** How many of [dots] show [fraction]: anything above nothing has at least one. */
internal fun shareDots(fraction: Float, dots: Int): Int =
    if (!(fraction > 0f) || dots <= 0) 0 else (fraction.coerceAtMost(1f) * dots).roundToInt().coerceAtLeast(1)

/** One value beside the largest of a list: a thin bar, or a row of dots. [fraction] is read only while drawing. */
@Composable
fun ShareBar(fraction: () -> Float, color: Color, modifier: Modifier = Modifier) {
    when (LocalFinoraStyle.current.charts) {
        ChartLook.Smooth -> Spacer(
            modifier
                .fillMaxWidth()
                .height(BarHeight)
                .clip(PillShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .drawBehind {
                    val part = fraction().coerceIn(0f, 1f)
                    if (part > 0f) drawRoundRect(color, size = Size(size.width * part, size.height), cornerRadius = CornerRadius(size.height / 2f))
                },
        )
        ChartLook.Dots -> {
            val rest = MaterialTheme.colorScheme.onSurface
            Canvas(modifier.fillMaxWidth().height(RowDot * 2)) {
                val radius = RowDot.toPx()
                val gaps = ((size.width - 2 * radius) / RowStep.toPx()).toInt().coerceAtLeast(0)
                // From edge to edge, so the rows of a list end on one line.
                val step = if (gaps == 0) 0f else (size.width - 2 * radius) / gaps
                val lit = shareDots(fraction(), gaps + 1)
                for (dot in 0..gaps) drawCircle(if (dot < lit) color else rest, radius, Offset(radius + dot * step, radius), if (dot < lit) 1f else REST_ALPHA)
            }
        }
    }
}
