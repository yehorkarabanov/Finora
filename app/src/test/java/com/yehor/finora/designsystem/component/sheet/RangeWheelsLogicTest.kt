package com.yehor.finora.designsystem.component.sheet

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RangeWheelsLogicTest {
    private val today = LocalDate.of(2026, 11, 10)

    @Test fun crossYearRangeCountsMonths() =
        assertEquals(RangeValidity.Valid(4), RangeWheelsLogic.validate(YearMonth.of(2025, 11), YearMonth.of(2026, 2), today))

    @Test fun singleMonthIsOne() =
        assertEquals(RangeValidity.Valid(1), RangeWheelsLogic.validate(YearMonth.of(2026, 11), YearMonth.of(2026, 11), today))

    @Test fun endBeforeStart() =
        assertEquals(RangeValidity.EndBeforeStart, RangeWheelsLogic.validate(YearMonth.of(2026, 3), YearMonth.of(2026, 1), today))

    @Test fun futureEnd() =
        assertEquals(RangeValidity.InFuture, RangeWheelsLogic.validate(YearMonth.of(2026, 10), YearMonth.of(2026, 12), today))

    @Test fun yearsWithoutDataAreCurrentYearOnly() = assertEquals(listOf(2026), RangeWheelsLogic.years(today, null))

    @Test fun yearsStartAtEarliestData() = assertEquals((2024..2026).toList(), RangeWheelsLogic.years(today, LocalDate.of(2024, 5, 1)))

    @Test fun yearsFromCurrentYearData() = assertEquals(listOf(2026), RangeWheelsLogic.years(today, LocalDate.of(2026, 1, 1)))

    @Test fun growAddsOlderYearsAndKeepsExisting() =
        assertEquals(listOf(2023, 2024, 2025, 2026), RangeWheelsLogic.grow(listOf(2025, 2026), listOf(2023, 2024, 2025, 2026)))

    @Test fun growNeverDropsYears() = assertEquals(listOf(2024, 2025, 2026), RangeWheelsLogic.grow(listOf(2024, 2025, 2026), listOf(2026)))

    @Test fun yearsWithFutureOnlyDataAreCurrentYear() = assertEquals(listOf(2026), RangeWheelsLogic.years(today, LocalDate.of(2027, 3, 1)))

    private fun d(month: Int, day: Int) = LocalDate.of(2026, month, day)

    @Test fun toMonthsContaining() = assertEquals(
        DateRangeResult.Months(YearMonth.of(2026, 10), YearMonth.of(2026, 11)),
        RangeWheelsLogic.toMonths(DateRangeResult.Days(d(10, 3), d(11, 9))),
    )

    @Test fun toDaysClampsToToday() = assertEquals(
        DateRangeResult.Days(d(10, 1), d(11, 10)),
        RangeWheelsLogic.toDays(DateRangeResult.Months(YearMonth.of(2026, 10), YearMonth.of(2026, 11)), today),
    )

    @Test fun wholeMonthsEndOfMonth() = assertTrue(RangeWheelsLogic.isWholeMonths(DateRangeResult.Days(d(9, 1), d(10, 31)), today))

    @Test fun wholeMonthsToday() = assertTrue(RangeWheelsLogic.isWholeMonths(DateRangeResult.Days(d(11, 1), d(11, 10)), today))

    @Test fun notWholeMonths() = assertFalse(RangeWheelsLogic.isWholeMonths(DateRangeResult.Days(d(11, 3), d(11, 9)), today))

    @Test fun normalizeClampsFutureEnd() {
        assertEquals(
            DateRangeResult.Days(d(11, 1), d(11, 10)),
            RangeWheelsLogic.normalize(DateRangeResult.Days(d(11, 1), d(11, 30)), today),
        )
        assertEquals(
            DateRangeResult.Months(YearMonth.of(2026, 11), YearMonth.of(2026, 11)),
            RangeWheelsLogic.normalize(DateRangeResult.Months(YearMonth.of(2026, 11), YearMonth.of(2026, 12)), today),
        )
    }

    @Test fun opensInCalendarOnlyWithExactDates() {
        val partial = DateRangeResult.Days(d(11, 3), d(11, 9))
        assertTrue(RangeWheelsLogic.opensInCalendar(partial, showExactDates = true, today))
        assertFalse(RangeWheelsLogic.opensInCalendar(partial, showExactDates = false, today))
        val months = DateRangeResult.Months(YearMonth.of(2026, 10), YearMonth.of(2026, 11))
        assertFalse(RangeWheelsLogic.opensInCalendar(months, showExactDates = true, today))
    }
}
