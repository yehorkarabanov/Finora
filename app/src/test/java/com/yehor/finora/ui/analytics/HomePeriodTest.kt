package com.yehor.finora.ui.analytics

import com.yehor.finora.domain.analytics.BucketUnit
import com.yehor.finora.ui.analytics.HomeMode.DAYS
import com.yehor.finora.ui.analytics.HomeMode.MONTHS
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomePeriodTest {
    private val nov10 = LocalDate.of(2026, 11, 10)
    private fun ym(y: Int, m: Int) = YearMonth.of(y, m)

    @Test fun currentDaysIsThisMonth() = assertEquals(HomePeriod(DAYS, ym(2026, 11), ym(2026, 11)), HomePeriod.current(DAYS, nov10))
    @Test fun currentMonthsIsThisYear() = assertEquals(HomePeriod(MONTHS, ym(2026, 1), ym(2026, 12)), HomePeriod.current(MONTHS, nov10))
    @Test fun shiftByRangeLength() = assertEquals(HomePeriod(DAYS, ym(2025, 7), ym(2025, 10)), HomePeriod(DAYS, ym(2025, 11), ym(2026, 2)).shifted(-1))
    @Test fun cannotShiftPastToday() = assertFalse(HomePeriod.current(DAYS, nov10).canShiftForward(nov10))
    @Test fun canShiftForwardFromPast() = assertTrue(HomePeriod(DAYS, ym(2026, 9), ym(2026, 9)).canShiftForward(nov10))
    @Test fun crossYearDayBuckets() {
        val (u, b) = HomePeriod(DAYS, ym(2025, 12), ym(2026, 1)).buckets(ZoneOffset.UTC, nov10)
        assertEquals(BucketUnit.DAY, u); assertEquals(62, b.size)
    }
    @Test fun leapFebruary() = assertEquals(29, HomePeriod(DAYS, ym(2028, 2), ym(2028, 2)).buckets(ZoneOffset.UTC, LocalDate.of(2028, 3, 1)).second.size)
    @Test fun longDaysRangeFallsBackToMonths() = assertEquals(BucketUnit.MONTH, HomePeriod(DAYS, ym(2025, 1), ym(2025, 12)).buckets(ZoneOffset.UTC, nov10).first)
    @Test fun lastElapsedIndexIsToday() = assertEquals(9, HomePeriod.current(DAYS, nov10).lastElapsedIndex(nov10))

    @Test fun monthsBucketsAndElapsedIndex() {
        val p = HomePeriod.current(MONTHS, nov10)
        assertEquals(12, p.buckets(ZoneOffset.UTC, nov10).second.size)
        assertEquals(10, p.lastElapsedIndex(nov10))
    }
    @Test fun pastAndFutureElapsedIndex() {
        val past = HomePeriod(DAYS, ym(2026, 9), ym(2026, 9))
        assertEquals(29, past.lastElapsedIndex(nov10))
        assertEquals(-1, HomePeriod(DAYS, ym(2027, 1), ym(2027, 1)).lastElapsedIndex(nov10))
    }
    @Test fun clampShiftsBackUntilNotAfterToday() {
        assertEquals(HomePeriod(DAYS, ym(2026, 9), ym(2026, 11)), HomePeriod(DAYS, ym(2026, 12), ym(2027, 2)).clampedTo(nov10))
    }
    @Test fun withModeConversions() {
        val months = HomePeriod(MONTHS, ym(2025, 1), ym(2025, 12))
        assertEquals(HomePeriod(DAYS, ym(2025, 12), ym(2025, 12)), months.withMode(DAYS, nov10))
        assertEquals(HomePeriod(MONTHS, ym(2026, 1), ym(2026, 12)), HomePeriod.current(DAYS, nov10).withMode(MONTHS, nov10))
    }

    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)
    private fun days(y: Int, m: Int) = HomePeriod(DAYS, ym(y, m), ym(y, m))

    @Test fun `an unfinished month is compared with as many days`() =
        assertEquals(d(2026, 11, 1) to d(2026, 11, 27), days(2026, 12).comparedRange(d(2026, 12, 27)))
    @Test fun `a longer month is compared with all of a shorter one`() =
        assertEquals(d(2027, 2, 1) to d(2027, 2, 28), days(2027, 3).comparedRange(d(2027, 3, 31)))
    @Test fun `a finished month is compared with all of the one before`() {
        assertEquals(d(2026, 9, 1) to d(2026, 9, 30), days(2026, 10).comparedRange(d(2026, 12, 27)))
        assertEquals("also with a longer one", d(2026, 1, 1) to d(2026, 1, 31), days(2026, 2).comparedRange(d(2026, 12, 27)))
    }
    @Test fun `the first day is compared with one day`() =
        assertEquals(d(2026, 11, 1) to d(2026, 11, 1), days(2026, 12).comparedRange(d(2026, 12, 1)))
    @Test fun `a year is compared with the same days of the year before`() =
        assertEquals(d(2025, 1, 1) to d(2025, 12, 27), HomePeriod.current(MONTHS, d(2026, 12, 27)).comparedRange(d(2026, 12, 27)))

    private fun months(period: HomePeriod, today: LocalDate): List<YearMonth> {
        val (unit, buckets) = period.spendingBuckets(ZoneOffset.UTC, today)
        assertEquals(BucketUnit.MONTH, unit)
        assertEquals(buckets.indices.toList(), buckets.map { it.index })
        return buckets.map { YearMonth.from(it.fromDate) }
    }

    @Test fun `one month of days has a bucket per day`() {
        val (unit, buckets) = days(2026, 12).spendingBuckets(ZoneOffset.UTC, d(2026, 12, 27))
        assertEquals(BucketUnit.DAY, unit)
        assertEquals(31, buckets.size)
    }
    @Test fun `anything longer has a bucket per month`() {
        val today = d(2026, 12, 27)
        assertEquals(listOf(ym(2026, 11), ym(2026, 12)), months(HomePeriod(DAYS, ym(2026, 11), ym(2026, 12)), today))
        assertEquals(listOf(ym(2026, 12)), months(HomePeriod(MONTHS, ym(2026, 12), ym(2026, 12)), today))
    }
    @Test fun `a long period keeps its latest twelve months`() {
        val twoYears = HomePeriod(MONTHS, ym(2025, 1), ym(2026, 12))
        assertEquals((1..12).map { ym(2026, it) }, months(twoYears, d(2026, 12, 27)))
        assertEquals("of those that have begun", (0L..11L).map { ym(2025, 7).plusMonths(it) }, months(twoYears, d(2026, 6, 10)))
        assertEquals("twelve in any case", (1..12).map { ym(2025, it) }, months(twoYears, d(2025, 3, 10)))
    }
}
