package com.yehor.finora.designsystem.nothing.chart

import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalInspectionMode
import com.yehor.finora.designsystem.chart.WaveGeometry
import com.yehor.finora.designsystem.chart.WavePoint
import com.yehor.finora.designsystem.chart.rememberDrawIn
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.nothing.Dots
import kotlin.math.hypot

/** Places [step] apart along the lines of [runs], each with how far along the whole width it is. The end itself is left out. */
internal fun threadDots(runs: List<List<WavePoint>>, step: Float): List<WavePoint> {
    val end = runs.lastOrNull()?.lastOrNull() ?: return emptyList()
    val dots = mutableListOf<WavePoint>()
    runs.forEach { run ->
        // How far the next dot is from the start of the segment.
        var next = 0f
        run.zipWithNext { from, to ->
            val length = hypot(to.x - from.x, to.y - from.y)
            while (next < length) {
                val part = next / length
                dots += WavePoint(from.x + (to.x - from.x) * part, from.y + (to.y - from.y) * part)
                next += step
            }
            next -= length
        }
    }
    return dots.filter { hypot(it.x - end.x, it.y - end.y) >= step }
}

/** The small line of an account as a dotted thread, brighter towards its last value. */
@Composable
internal fun DotThread(values: List<Long?>, modifier: Modifier, color: Color?, movedAt: () -> Long) {
    val line = color ?: MaterialTheme.finance.income
    val drawIn = rememberDrawIn(values, instant = rememberReduceMotion() || LocalInspectionMode.current, movedAt)
    Spacer(
        modifier.drawWithCache {
            val edge = Dots.Trend.Edge.toPx()
            val runs = WaveGeometry.layout(values, size.width - 2 * edge, size.height, edge, edge, includeZero = false).runs
                .map { run -> run.map { WavePoint(it.x + edge, it.y) } }
            val dots = threadDots(runs, Dots.Trend.Step.toPx())
            val last = runs.lastOrNull()?.lastOrNull()
            onDrawBehind {
                clipRect(right = drawIn.progress.value * size.width) {
                    dots.forEach { drawCircle(line, Dots.Trend.Dot.toPx(), Offset(it.x, it.y), 0.4f + 0.5f * (it.x / size.width)) }
                    if (last != null) drawCircle(line, Dots.Trend.Last.toPx(), Offset(last.x, last.y))
                }
            }
        },
    )
}
