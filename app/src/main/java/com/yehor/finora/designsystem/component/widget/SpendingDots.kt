package com.yehor.finora.designsystem.component.widget

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.yehor.finora.designsystem.dots.DotsAppear
import com.yehor.finora.designsystem.dots.rememberDotsAppear
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.mark
import kotlin.math.sqrt

private const val WEEK = 7

/** Most months touch so many weeks. One that touches six has its weeks closer together, so every month is as high. */
private const val WEEKS = 5
private const val MONTHS_IN_ROW = 4

/** Height of a week, and of the dot of a month. */
private val RowHeight = 15.5.dp

/** Diameters in dp: of a day without spending, and how much the one that cost most is larger. */
private const val QUIET_DOT = 3.5f
private const val DOT_GROWTH = 10

/** What was [spent] in a day or a month; null where it is not known or still to come. [label] stands under a month. */
data class SpendingDay(val spent: Long?, val label: String)

/** Diameter of a day's dot in dp: its area grows with [spent]. */
internal fun dayDot(spent: Long?, largest: Long): Float {
    if (spent == null || spent <= 0 || largest <= 0) return QUIET_DOT
    return (QUIET_DOT + DOT_GROWTH * sqrt(spent.toDouble() / largest)).toFloat()
}

/** What is drawn, by its place in the calendar: a day of another month has the same place, not the same number. */
private data class SpendingDrawing(val offset: Int, val dots: List<Float>, val red: Int?) {
    fun size(place: Int): Float = dots.getOrNull(place - offset) ?: QUIET_DOT
    fun isRed(place: Int): Boolean = red != null && place == red + offset
}

private class DotColors(val quiet: Color, val spent: Color, val red: Color)

/**
 * The [days] of a month as dots under the letters of its [week], the first one [offset] places in; or, without a [week], up
 * to 12 months over their labels. The larger a dot, the more was spent; the [red] one cost most. Every month is as high
 * as one of five weeks. Screen readers get the [description].
 */
@Composable
fun SpendingDots(days: List<SpendingDay>, offset: Int, week: List<String>, red: Int?, description: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val colors = DotColors(quiet = scheme.onSurfaceVariant, spent = scheme.onSurface, red = MaterialTheme.mark)
    val largest = days.maxOfOrNull { it.spent ?: 0L } ?: 0L
    val appear = rememberDotsAppear(SpendingDrawing(offset, days.map { dayDot(it.spent, largest) }, red), pace = FinoraMotion.Dots.Widget)
    Column(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description }) {
        if (week.isEmpty()) Months(days, appear, colors) else Weeks(week, appear, colors)
    }
}

@Composable
private fun Weeks(week: List<String>, appear: DotsAppear<SpendingDrawing>, colors: DotColors) {
    Row {
        week.forEach { letter -> DotLabel(letter, Modifier.weight(1f)) }
    }
    Spacer(
        Modifier.fillMaxWidth().height(RowHeight * WEEKS).drawBehind {
            val column = size.width / WEEK
            val weeks = maxOf(WEEKS, (appear.shown.offset + appear.shown.dots.size + WEEK - 1) / WEEK)
            val row = size.height / weeks
            val scale = WEEKS.toFloat() / weeks
            appear.shown.dots.indices.forEach { index ->
                val place = index + appear.shown.offset
                val x = column * (place % WEEK + 0.5f)
                val y = row * (place / WEEK + 0.5f)
                drawDay(appear, index, colors, Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - x else x, y), scale)
            }
        },
    )
}

@Composable
private fun Months(months: List<SpendingDay>, appear: DotsAppear<SpendingDrawing>, colors: DotColors) {
    Column(Modifier.heightIn(min = RowHeight * WEEKS), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
        months.indices.chunked(MONTHS_IN_ROW).forEach { row ->
            Row {
                row.forEach { index ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.fillMaxWidth().height(RowHeight).drawBehind { drawDay(appear, index, colors, center) })
                        DotLabel(months[index].label)
                    }
                }
                // Months of a last row that is not full stand under those above them.
                if (row.size < MONTHS_IN_ROW) Spacer(Modifier.weight((MONTHS_IN_ROW - row.size).toFloat()))
            }
        }
    }
}

@Composable
private fun DotLabel(text: String, modifier: Modifier = Modifier) = Text(
    text,
    modifier,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    style = MaterialTheme.typography.labelSmall,
    textAlign = TextAlign.Center,
    maxLines = 1,
    softWrap = false,
)

/** The dots grow one after another, each from what stood in its place. */
private fun DrawScope.drawDay(appear: DotsAppear<SpendingDrawing>, index: Int, colors: DotColors, at: Offset, scale: Float = 1f) {
    val place = index + appear.shown.offset
    val light = appear.light(index.toFloat() / appear.shown.dots.size)
    fun color(drawing: SpendingDrawing?) = when {
        drawing == null || drawing.size(place) <= QUIET_DOT -> colors.quiet
        drawing.isRed(place) -> colors.red
        else -> colors.spent
    }
    val size = lerp(appear.before?.size(place) ?: QUIET_DOT, appear.shown.size(place), light)
    drawCircle(lerp(color(appear.before), color(appear.shown), light), size.dp.toPx() / 2 * scale, at)
}
