package com.yehor.finora.designsystem.component.sheet

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** What a range sheet confirms: whole months, or exact days (both ends inclusive). */
sealed interface DateRangeResult {
    data class Months(val from: YearMonth, val to: YearMonth) : DateRangeResult
    data class Days(val start: LocalDate, val end: LocalDate) : DateRangeResult
}

sealed interface RangeValidity {
    data class Valid(val months: Int) : RangeValidity
    data object EndBeforeStart : RangeValidity
    data object InFuture : RangeValidity
}

object RangeWheelsLogic {
    fun validate(from: YearMonth, to: YearMonth, today: LocalDate): RangeValidity = when {
        to.isBefore(from) -> RangeValidity.EndBeforeStart
        to.isAfter(YearMonth.from(today)) -> RangeValidity.InFuture
        else -> RangeValidity.Valid(ChronoUnit.MONTHS.between(from, to).toInt() + 1)
    }

    /** Year of the earliest data (current year when none) through the current year. */
    fun years(today: LocalDate, earliest: LocalDate?): List<Int> {
        val start = (earliest?.year ?: today.year).coerceAtMost(today.year)
        return (start..today.year).toList()
    }

    /** [current] widened with [wanted]: sorted, no duplicates, never loses a year. */
    fun grow(current: List<Int>, wanted: List<Int>): List<Int> = (current + wanted).distinct().sorted()

    /** The months containing [days]. */
    fun toMonths(days: DateRangeResult.Days): DateRangeResult.Months =
        DateRangeResult.Months(YearMonth.from(days.start), YearMonth.from(days.end))

    /** First day of `from` through the end of `to`, but not past [today]. */
    fun toDays(months: DateRangeResult.Months, today: LocalDate): DateRangeResult.Days =
        DateRangeResult.Days(months.from.atDay(1), minOf(months.to.atEndOfMonth(), today))

    /** The days of either kind of range, up to [today]. */
    fun daysOf(range: DateRangeResult, today: LocalDate): DateRangeResult.Days = when (range) {
        is DateRangeResult.Days -> range
        is DateRangeResult.Months -> toDays(range, today)
    }

    /** Starts on day 1 and ends on its month's last day or on [today]. */
    fun isWholeMonths(days: DateRangeResult.Days, today: LocalDate): Boolean =
        days.start.dayOfMonth == 1 && (days.end == days.end.withDayOfMonth(days.end.lengthOfMonth()) || days.end == today)

    /** End (and Months.to) clamped to today; start clamped to ≤ end. */
    fun normalize(initial: DateRangeResult, today: LocalDate): DateRangeResult = when (initial) {
        is DateRangeResult.Months -> {
            val to = minOf(initial.to, YearMonth.from(today))
            DateRangeResult.Months(minOf(initial.from, to), to)
        }
        is DateRangeResult.Days -> {
            val end = minOf(initial.end, today)
            DateRangeResult.Days(minOf(initial.start, end), end)
        }
    }

    /** A partial-month [initial] opens in the calendar, if the sheet offers exact dates. */
    fun opensInCalendar(initial: DateRangeResult, showExactDates: Boolean, today: LocalDate): Boolean =
        showExactDates && initial is DateRangeResult.Days && !isWholeMonths(initial, today)
}
