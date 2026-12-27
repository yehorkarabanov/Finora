package com.yehor.finora.designsystem.chart

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.dots.rememberDotsAppear
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.mark

/** Height of the columns, in dots. */
private const val ROWS = 8

/** Fewer months than this stand at the end of the line, after months without anything. */
private const val COLUMNS = 12

/** Between two dots of a column. */
private val RowStep = 9.6.dp

/** The radius of a lit dot. */
private val Lit = 2.9.dp

/** The same of a place without one. */
private val Unlit = 1.1.dp
private const val UNLIT_ALPHA = 0.35f

/** How strong the oldest month is, and the one before the last. */
private const val OLDEST = 0.35f
private const val LATEST = 0.95f

/**
 * How many of something there were in each of the latest months, as columns of dots that get stronger towards the last one,
 * which is red. [labels] stand under the months of their place, those of the first and the last month before the others.
 * Without [values] there are only places. Read as a whole, by its [description].
 */
@Composable
fun MonthColumns(values: List<Int>, labels: Map<Int, String>, description: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val mark = MaterialTheme.mark
    val before = (COLUMNS - values.size).coerceAtLeast(0)
    val columns = before + values.size
    val appear = rememberDotsAppear(values)
    Column(modifier.fillMaxWidth().clearAndSetSemantics { if (values.isNotEmpty()) contentDescription = description }) {
        Spacer(
            Modifier.fillMaxWidth().height(RowStep * ROWS).drawBehind {
                val dots = dotColumns(appear.shown.map { it.toLong() }, ROWS, markPeak = false).dots
                repeat(columns) { column ->
                    val month = column - before
                    val x = size.width * (column + 0.5f) / columns
                    val last = month == dots.lastIndex
                    val strength = OLDEST + (LATEST - OLDEST) * month / dots.size.coerceAtLeast(1)
                    val light = if (month < 0) 0f else appear.light(month.toFloat() / dots.size)
                    val color = if (last) mark else scheme.onSurface.copy(alpha = strength)
                    repeat(ROWS) { row ->
                        val at = Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - x else x, size.height - RowStep.toPx() * (row + 0.5f))
                        val lit = if (row < (dots.getOrNull(month) ?: 0)) light else 0f
                        val radius = Unlit.toPx() + (Lit - Unlit).toPx() * lit
                        drawCircle(lerp(scheme.onSurfaceVariant.copy(alpha = UNLIT_ALPHA), color, lit), radius, at)
                    }
                }
            },
        )
        MonthLabels(labels.mapKeys { (it.key + before + 0.5f) / columns }, Modifier.padding(top = FinoraSpacing.xs))
    }
}

/** Texts under their places along a line, each where it does not touch another: those at the ends first. */
@Composable
private fun MonthLabels(labels: Map<Float, String>, modifier: Modifier) {
    val places = labels.keys.sorted()
    val inOrder = (listOfNotNull(places.lastOrNull(), places.firstOrNull()) + places).distinct()
    Layout(
        content = {
            inOrder.forEach {
                Text(labels.getValue(it), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        },
        modifier = modifier.fillMaxWidth(),
    ) { texts, constraints ->
        val gap = FinoraSpacing.sm.roundToPx()
        val taken = mutableListOf<IntRange>()
        val placed = texts.mapIndexedNotNull { index, text ->
            val label = text.measure(Constraints(maxWidth = constraints.maxWidth))
            val x = (constraints.maxWidth * inOrder[index] - label.width / 2f).toInt().coerceIn(0, constraints.maxWidth - label.width)
            val span = x - gap..x + label.width + gap
            if (taken.any { other -> span.first < other.last && other.first < span.last }) null else (label to x).also { taken += x..x + it.first.width }
        }
        layout(constraints.maxWidth, placed.maxOfOrNull { it.first.height } ?: 0) { placed.forEach { (text, x) -> text.placeRelative(x, 0) } }
    }
}
