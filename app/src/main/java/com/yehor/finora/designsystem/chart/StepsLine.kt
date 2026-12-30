package com.yehor.finora.designsystem.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.mark
import com.yehor.finora.designsystem.theme.nothing.Dots

/** What became of one time of something that repeats, or will: a full circle, a red ring, the next one, later ones, and ones that wait for a pause to end. */
enum class StepMark { Done, Missed, Next, Later, Off }

/** One time, under its short [label]: "Jan", "15", "2027". */
data class TimeStep(val label: String, val mark: StepMark)

/** So many circles keep their labels apart at a large text. */
private const val LARGE_TEXT_STEPS = 5

/** At most [max] of [steps], around the first one that is still to come. */
internal fun stepsAround(steps: List<TimeStep>, max: Int): List<TimeStep> {
    val next = steps.indexOfFirst { it.mark != StepMark.Done && it.mark != StepMark.Missed }.let { if (it < 0) steps.size else it }
    val start = (next - max / 2).coerceIn(0, (steps.size - max).coerceAtLeast(0))
    return steps.drop(start).take(max)
}

/** The times something happened and will happen, in a line over the whole width. Read as a whole, by its [description], or not at all when that is empty. */
@Composable
fun StepsLine(steps: List<TimeStep>, description: String, modifier: Modifier = Modifier) {
    val shown = if (isLargeText()) stepsAround(steps, LARGE_TEXT_STEPS) else steps
    val scheme = MaterialTheme.colorScheme
    val mark = MaterialTheme.mark
    Row(modifier.fillMaxWidth().clearAndSetSemantics { if (description.isNotEmpty()) contentDescription = description }) {
        shown.forEach { step ->
            val next = step.mark == StepMark.Next
            Column(Modifier.weight(1f), Arrangement.spacedBy(FinoraSpacing.xs), Alignment.CenterHorizontally) {
                Canvas(Modifier.size(Dots.Steps.Circle)) {
                    when (step.mark) {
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
                Text(step.label, style = MaterialTheme.typography.labelMedium, color = if (next) scheme.onSurface else scheme.onSurfaceVariant, maxLines = 1, softWrap = false)
            }
        }
    }
}

private fun DrawScope.ring(color: Color, alpha: Float = 1f, dashed: Boolean = false) {
    val line = Dots.Steps.Line.toPx()
    val dash = Dots.Steps.Dash.toPx()
    val effect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(dash, dash)) else null
    drawCircle(color, (size.minDimension - line) / 2, alpha = alpha, style = Stroke(line, pathEffect = effect))
}
