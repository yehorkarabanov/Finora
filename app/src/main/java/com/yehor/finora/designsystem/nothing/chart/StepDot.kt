package com.yehor.finora.designsystem.nothing.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.yehor.finora.designsystem.chart.StepMark
import com.yehor.finora.designsystem.theme.mark
import com.yehor.finora.designsystem.theme.nothing.Dots

/** One time of something that repeats: a circle that says by its look what became of it. */
@Composable
internal fun StepDot(step: StepMark, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val mark = MaterialTheme.mark
    Canvas(modifier.size(Dots.Steps.Circle)) {
        when (step) {
            StepMark.Done -> drawCircle(scheme.onSurface)
            StepMark.Missed -> ring(mark)
            StepMark.Next -> {
                drawCircle(scheme.onSurface, alpha = Dots.Steps.NEXT)
                ring(scheme.onSurface)
            }
            StepMark.Later -> ring(scheme.onSurfaceVariant, Dots.Steps.LATER)
            StepMark.Off -> ring(scheme.onSurfaceVariant, Dots.Steps.LATER, dashed = true)
        }
    }
}

private fun DrawScope.ring(color: Color, alpha: Float = 1f, dashed: Boolean = false) {
    val line = Dots.Steps.Line.toPx()
    val dash = Dots.Steps.Dash.toPx()
    val effect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(dash, dash)) else null
    drawCircle(color, (size.minDimension - line) / 2, alpha = alpha, style = Stroke(line, pathEffect = effect))
}
