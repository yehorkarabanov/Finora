package com.yehor.finora.designsystem.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import com.yehor.finora.designsystem.theme.ChartLook
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.finance

/** Solid mint "This period" next to dashed grey "previous"; nothing where the chart does not draw the previous one. */
@Composable
fun CompareLegend(current: String, previous: String, modifier: Modifier = Modifier) {
    if (LocalFinoraStyle.current.charts != ChartLook.Smooth) return
    val variant = MaterialTheme.colorScheme.onSurfaceVariant
    val line = MaterialTheme.finance.income
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        LegendSwatch(line, dashed = false)
        Text(current, style = MaterialTheme.typography.labelSmall, color = variant, modifier = Modifier.padding(start = FinoraSpacing.xs))
        Spacer(Modifier.width(FinoraSpacing.md))
        LegendSwatch(variant, dashed = true)
        Text(previous, style = MaterialTheme.typography.labelSmall, color = variant, modifier = Modifier.padding(start = FinoraSpacing.xs))
    }
}

@Composable
private fun LegendSwatch(color: Color, dashed: Boolean) {
    Canvas(Modifier.size(Dimens.Chart.LegendLineWidth, FinoraSize.track)) {
        drawLine(
            color,
            Offset(0f, size.height / 2),
            Offset(size.width, size.height / 2),
            strokeWidth = FinoraSize.ring.toPx(),
            pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(Dimens.Chart.LegendDash.toPx(), Dimens.Chart.LegendGap.toPx())) else null,
        )
    }
}
