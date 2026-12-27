package com.yehor.finora.designsystem.component.input

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Locale

sealed interface CalendarMode {
    data class Single(val date: LocalDate) : CalendarMode

    /** end == null while only the start is picked. */
    data class Range(val start: LocalDate, val end: LocalDate?) : CalendarMode
}

object CalendarLogic {
    const val MIN_YEAR = 2000
    const val MAX_YEAR = 2100

    /** Rows of 7; null pads days outside [month]. Rows = only as many as the month needs. */
    fun weeks(month: YearMonth, firstDayOfWeek: DayOfWeek): List<List<LocalDate?>> {
        val leading = Math.floorMod(month.atDay(1).dayOfWeek.value - firstDayOfWeek.value, 7)
        val cells = List(leading) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
        return cells.chunked(7).map { row -> row + List(7 - row.size) { null } }
    }

    fun firstDayOfWeek(locale: Locale): DayOfWeek = WeekFields.of(locale).firstDayOfWeek

    /** 7 labels from firstDayOfWeek: SHORT_STANDALONE, capitalized, take(2). */
    fun weekdayLabels(locale: Locale): List<String> {
        val first = firstDayOfWeek(locale)
        return (0 until 7).map { capitalized(first.plus(it.toLong()).getDisplayName(TextStyle.SHORT_STANDALONE, locale), locale).take(2) }
    }

    /** The same days as single letters, for a week that is only a few dots wide. */
    fun weekdayLetters(locale: Locale): List<String> {
        val first = firstDayOfWeek(locale)
        return (0 until 7).map { capitalized(first.plus(it.toLong()).getDisplayName(TextStyle.NARROW_STANDALONE, locale), locale) }
    }

    /** "Ноябрь 2026" / "November 2026": FULL_STANDALONE, capitalized, space, year. */
    fun monthTitle(month: YearMonth, locale: Locale): String =
        capitalized(month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale), locale) + " " + month.year

    fun isSelectable(date: LocalDate, minDate: LocalDate?, maxDate: LocalDate?): Boolean =
        (minDate == null || date >= minDate) && (maxDate == null || date <= maxDate)

    /** First and last month the picker can show: min/max date months, else MIN_YEAR-01 / MAX_YEAR-12. */
    fun monthBounds(minDate: LocalDate?, maxDate: LocalDate?): ClosedRange<YearMonth> =
        (minDate?.let(YearMonth::from) ?: YearMonth.of(MIN_YEAR, 1))..(maxDate?.let(YearMonth::from) ?: YearMonth.of(MAX_YEAR, 12))

    /** A month in the month grid is enabled if any of its days is selectable. */
    fun isMonthSelectable(month: YearMonth, minDate: LocalDate?, maxDate: LocalDate?): Boolean =
        (minDate == null || month.atEndOfMonth() >= minDate) && (maxDate == null || month.atDay(1) <= maxDate)

    fun tapRange(current: CalendarMode.Range, date: LocalDate): CalendarMode.Range =
        if (current.end == null && date >= current.start) current.copy(end = date) else CalendarMode.Range(date, null)

    /** Clamp into [minDate, maxDate]; for Range also swap if end < start. */
    fun coerce(mode: CalendarMode, minDate: LocalDate?, maxDate: LocalDate?): CalendarMode = when (mode) {
        is CalendarMode.Single -> CalendarMode.Single(mode.date.clamped(minDate, maxDate))
        is CalendarMode.Range -> {
            val start = mode.start.clamped(minDate, maxDate)
            val end = mode.end?.clamped(minDate, maxDate)
            if (end != null && end < start) CalendarMode.Range(end, start) else CalendarMode.Range(start, end)
        }
    }

    /** Inclusive day count (replaces ui/common inclusiveDays). */
    fun days(start: LocalDate, end: LocalDate): Int = ChronoUnit.DAYS.between(start, end).toInt() + 1

    /** Month to open on: the selected date / range start, clamped into monthBounds. */
    fun initialMonth(mode: CalendarMode, minDate: LocalDate?, maxDate: LocalDate?): YearMonth {
        val date = when (mode) {
            is CalendarMode.Single -> mode.date
            is CalendarMode.Range -> mode.start
        }
        val bounds = monthBounds(minDate, maxDate)
        return YearMonth.from(date).coerceIn(bounds.start, bounds.endInclusive)
    }

    /** First letter in title case for [locale]: "ноябрь" -> "Ноябрь". */
    internal fun capitalized(text: String, locale: Locale): String = text.replaceFirstChar { it.titlecase(locale) }

    private fun LocalDate.clamped(minDate: LocalDate?, maxDate: LocalDate?): LocalDate {
        var result = this
        if (maxDate != null && result > maxDate) result = maxDate
        if (minDate != null && result < minDate) result = minDate
        return result
    }
}
