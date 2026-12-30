package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.designsystem.component.sheet.CurrencyPickerContent
import com.yehor.finora.designsystem.component.sheet.DateRangeResult
import com.yehor.finora.designsystem.component.sheet.DateTimeWheelsContent
import com.yehor.finora.designsystem.component.sheet.DateWheelsContent
import com.yehor.finora.designsystem.component.sheet.FinoraSheetBody
import com.yehor.finora.designsystem.component.sheet.FinoraSheetShape
import com.yehor.finora.designsystem.component.sheet.PeriodWheelsContent
import com.yehor.finora.designsystem.component.sheet.QuickRange
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.money.CurrencyRegistry
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

// The sheets for choosing as a look with dots has them: their rows lie on the sheet itself.

/** [content] on a sheet of the second look, without its window. */
@Composable
internal fun DotsSheetPreview(dark: Boolean, content: @Composable ColumnScope.() -> Unit) = PreviewTheme(dark, StyleId.NOTHING) {
    Surface(shape = FinoraSheetShape, color = MaterialTheme.colorScheme.surfaceContainer) { FinoraSheetBody(content) }
}

@Composable
private fun CurrencyPreview(dark: Boolean) = DotsSheetPreview(dark) {
    CurrencyPickerContent(
        selected = CurrencyRegistry.get("PLN"),
        onSelect = {},
        title = "Currency",
        currencies = CurrencyRegistry.all,
        modifier = Modifier.fillMaxHeight(),
        recent = listOf("EUR", "USD", "UAH").map(CurrencyRegistry::get),
    )
}

@Preview(widthDp = 360, heightDp = 720, name = "Currencies on the sheet, dark")
@Composable
private fun CurrencySheetDarkPreview() = CurrencyPreview(dark = true)

@Preview(widthDp = 360, heightDp = 720, name = "Currencies on the sheet, light")
@Composable
private fun CurrencySheetLightPreview() = CurrencyPreview(dark = false)

private val PreviewToday = LocalDate.of(2026, 12, 30)

@Composable
private fun DateTimePreview(dark: Boolean, date: LocalDate, calendar: Boolean = false) = DotsSheetPreview(dark) {
    DateTimeWheelsContent(date, LocalTime.of(14, 25), PreviewToday, PreviewToday.atTime(15, 0), { _, _ -> }, startsInCalendar = calendar)
}

@Preview(widthDp = 360, heightDp = 400, name = "Date and time, today")
@Composable
private fun DateTimeTodayPreview() = DateTimePreview(dark = true, PreviewToday)

@Preview(widthDp = 360, heightDp = 400, name = "Date and time, the calendar")
@Composable
private fun DateTimeCalendarPreview() = DateTimePreview(dark = true, LocalDate.of(2024, 3, 14), calendar = true)

@Preview(widthDp = 360, heightDp = 400, name = "Date and time, a far date")
@Composable
private fun DateTimeFarPreview() = DateTimePreview(dark = false, LocalDate.of(2024, 3, 14))

@Preview(widthDp = 360, heightDp = 400, name = "Date alone")
@Composable
private fun DateOnlyPreview() = DotsSheetPreview(dark = false) { DateWheelsContent("Starts on", LocalDate.of(2026, 12, 28), null, PreviewToday) {} }

@Composable
private fun PeriodPreview(dark: Boolean, initial: DateRangeResult, chosen: Int = -1) = DotsSheetPreview(dark) {
    val month = YearMonth.from(PreviewToday)
    val ranges = listOf(
        "Today" to DateRangeResult.Days(PreviewToday, PreviewToday),
        "Week" to DateRangeResult.Days(PreviewToday.minusDays(2), PreviewToday.plusDays(4)),
        "Month" to DateRangeResult.Months(month, month),
        "Year" to DateRangeResult.Months(month.withMonth(1), month),
    )
    PeriodWheelsContent(
        initial = initial,
        today = PreviewToday,
        earliest = LocalDate.of(2023, 5, 1),
        quickOptions = ranges.mapIndexed { index, (label, range) -> QuickRange(label, range, index == chosen) {} },
        onConfirm = {},
        showExactDates = true,
    )
}

@Preview(widthDp = 360, heightDp = 460, name = "Period, months")
@Composable
private fun PeriodMonthsPreview() = PeriodPreview(dark = true, DateRangeResult.Months(YearMonth.of(2026, 9), YearMonth.of(2026, 12)))

@Preview(widthDp = 360, heightDp = 460, name = "Period, exact dates")
@Composable
private fun PeriodDaysPreview() = PeriodPreview(dark = true, DateRangeResult.Days(LocalDate.of(2025, 12, 7), LocalDate.of(2026, 12, 18)))

@Preview(widthDp = 360, heightDp = 460, name = "Period, a quick range")
@Composable
private fun PeriodQuickPreview() = PeriodPreview(dark = false, DateRangeResult.Months(YearMonth.of(2026, 12), YearMonth.of(2026, 12)), chosen = 2)

@Preview(widthDp = 360, heightDp = 460, name = "Period, a quick week")
@Composable
private fun PeriodWeekPreview() = PeriodPreview(dark = false, DateRangeResult.Days(PreviewToday, PreviewToday), chosen = 1)
