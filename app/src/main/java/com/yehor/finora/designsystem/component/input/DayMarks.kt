package com.yehor.finora.designsystem.component.input

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth

/** The dot under a day. */
private val Mark = 3.dp

/** Between it and the lower edge of the day's circle. */
private val AboveEdge = 4.dp

/** The weakest that can still be seen. */
internal const val WEAKEST_MARK = 0.3f

/** Strength, 0..1, of the dot under each day of a month; a day that is not there has none. */
fun interface DayMarks {
    @Composable
    fun of(month: YearMonth): Map<LocalDate, Float>
}

/** Marks for every [CalendarPicker] below, which shows them in a look with dots. Null: there are none. */
val LocalDayMarks: ProvidableCompositionLocal<DayMarks?> = staticCompositionLocalOf { null }

/** From [WEAKEST_MARK] for the smallest to 1 for [largest]; 0 for a day without spending. */
internal fun dayMark(spent: Long, largest: Long): Float =
    if (spent <= 0L || largest <= 0L) 0f else (WEAKEST_MARK + (1f - WEAKEST_MARK) * (spent.toDouble() / largest).toFloat()).coerceAtMost(1f)

/** The dot in the circle of a day. */
internal fun Modifier.dayMark(strength: Float, color: Color): Modifier = if (strength <= 0f) this else drawBehind {
    val radius = Mark.toPx() / 2
    drawCircle(color, radius, Offset(size.width / 2, size.height - AboveEdge.toPx() - radius), alpha = strength)
}
