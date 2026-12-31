package com.yehor.finora.designsystem.nothing.chart

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.LayoutDirection
import com.yehor.finora.designsystem.nothing.dots.rememberDotsAppear
import com.yehor.finora.designsystem.theme.mark
import com.yehor.finora.designsystem.theme.nothing.Dots
import java.time.LocalDate
import java.time.YearMonth

/** A dot for every day of [day]'s month, [day] itself in the colour of the mark; those before [today] are pale. */
@Composable
internal fun MonthDots(day: LocalDate, today: LocalDate, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val mark = MaterialTheme.mark
    val month = YearMonth.from(day)
    val days = month.lengthOfMonth()
    val appear = rememberDotsAppear(day)
    Spacer(
        modifier.fillMaxWidth().height(Dots.Days.Height).drawBehind {
            val edge = Dots.Days.TheDay.toPx()
            for (number in 1..days) {
                val date = month.atDay(number)
                val x = edge + (size.width - edge * 2) * (number - 1) / (days - 1)
                val at = Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - x else x, size.height / 2)
                val light = appear.light((number - 1f) / days)
                if (date == day) {
                    drawCircle(mark, Dots.Days.Dot.toPx() + (Dots.Days.TheDay - Dots.Days.Dot).toPx() * light, at, light)
                } else {
                    drawCircle(scheme.onSurfaceVariant, Dots.Days.Dot.toPx(), at, if (date.isBefore(today)) Dots.Days.PAST * light else light)
                }
            }
        },
    )
}
