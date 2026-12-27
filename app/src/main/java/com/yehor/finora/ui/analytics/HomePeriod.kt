package com.yehor.finora.ui.analytics

import com.yehor.finora.domain.analytics.Bucket
import com.yehor.finora.domain.analytics.BucketUnit
import com.yehor.finora.domain.analytics.PeriodCalculator
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class HomeMode { DAYS, MONTHS }

/** The spending square has room for so many months. */
private const val SQUARE_MONTHS = 12L

/** Inclusive month range. DAYS default = current month; MONTHS default = Jan..Dec of current year. */
data class HomePeriod(val mode: HomeMode, val from: YearMonth, val to: YearMonth) {

    val monthCount: Int get() = (to.year - from.year) * 12 + (to.monthValue - from.monthValue) + 1

    /** Moves both ends by [monthCount] * [steps] months. */
    fun shifted(steps: Int): HomePeriod {
        val delta = monthCount.toLong() * steps
        return copy(from = from.plusMonths(delta), to = to.plusMonths(delta))
    }

    fun canShiftForward(today: LocalDate): Boolean = to.isBefore(YearMonth.from(today))

    /** Never starts after today's month. */
    fun clampedTo(today: LocalDate): HomePeriod {
        val current = YearMonth.from(today)
        if (!from.isAfter(current)) return this
        val overshoot = (from.year - current.year) * 12 + (from.monthValue - current.monthValue)
        val steps = (overshoot + monthCount - 1) / monthCount
        return shifted(-steps)
    }

    fun withMode(mode: HomeMode, today: LocalDate): HomePeriod = when (mode) {
        HomeMode.DAYS -> HomePeriod(mode, to, to).clampedTo(today)
        HomeMode.MONTHS -> HomePeriod(mode, YearMonth.of(to.year, 1), YearMonth.of(to.year, 12)).clampedTo(today)
    }

    /**
     * MONTHS, or DAYS over more than [MAX_DAY_MONTHS] months, give one MONTH bucket per month;
     * otherwise one DAY bucket per day. Buckets are not clipped to today.
     */
    fun buckets(zone: ZoneId, today: LocalDate): Pair<BucketUnit, List<Bucket>> {
        val first = from.atDay(1)
        val last = to.atEndOfMonth()
        val ranges = ArrayList<Pair<LocalDate, LocalDate>>()
        val unit: BucketUnit
        if (mode == HomeMode.DAYS && monthCount <= MAX_DAY_MONTHS) {
            unit = BucketUnit.DAY
            var d = first
            while (!d.isAfter(last)) {
                ranges += d to d
                d = d.plusDays(1)
            }
        } else {
            unit = BucketUnit.MONTH
            var m = from
            while (!m.isAfter(to)) {
                ranges += m.atDay(1) to m.atEndOfMonth()
                m = m.plusMonths(1)
            }
        }
        return unit to ranges.mapIndexed { i, (a, b) ->
            Bucket(
                index = i,
                fromDate = a,
                toDateInclusive = b,
                from = PeriodCalculator.startOfDay(a, zone),
                toExclusive = PeriodCalculator.startOfDay(b.plusDays(1), zone),
            )
        }
    }

    /** Index of the bucket containing [today]; lastIndex if the range is past; -1 if it is in the future. */
    fun lastElapsedIndex(today: LocalDate): Int {
        val unitIsDay = mode == HomeMode.DAYS && monthCount <= MAX_DAY_MONTHS
        val first = from.atDay(1)
        val last = to.atEndOfMonth()
        val count = if (unitIsDay) {
            (java.time.temporal.ChronoUnit.DAYS.between(first, last) + 1).toInt()
        } else {
            monthCount
        }
        return when {
            today.isBefore(first) -> -1
            today.isAfter(last) -> count - 1
            unitIsDay -> (today.toEpochDay() - first.toEpochDay()).toInt()
            else -> (today.year - from.year) * 12 + (today.monthValue - from.monthValue)
        }
    }

    companion object {
        const val MAX_DAY_MONTHS = 3

        fun current(mode: HomeMode, today: LocalDate): HomePeriod = when (mode) {
            HomeMode.DAYS -> YearMonth.from(today).let { HomePeriod(mode, it, it) }
            HomeMode.MONTHS -> HomePeriod(mode, YearMonth.of(today.year, 1), YearMonth.of(today.year, 12))
        }
    }
}

/** The days before that a period is measured against: as many as have passed of this one, or all of them once it is over. */
fun HomePeriod.comparedRange(today: LocalDate): Pair<LocalDate, LocalDate> {
    val before = shifted(-1)
    val first = before.from.atDay(1)
    val last = before.to.atEndOfMonth()
    if (to.atEndOfMonth().isBefore(today)) return first to last
    val passed = ChronoUnit.DAYS.between(from.atDay(1), today).coerceAtLeast(0)
    return first to minOf(first.plusDays(passed), last)
}

/** What Home's figures count: the days of one month, else every month. */
internal fun HomePeriod.countedBuckets(zone: ZoneId, today: LocalDate): Pair<BucketUnit, List<Bucket>> =
    (if (monthCount == 1) this else copy(mode = HomeMode.MONTHS)).buckets(zone, today)

/** What the spending square shows: the days of one month, else the up to 12 latest months, if there are as many that have begun. */
fun HomePeriod.spendingBuckets(zone: ZoneId, today: LocalDate): Pair<BucketUnit, List<Bucket>> {
    if (monthCount <= SQUARE_MONTHS) return countedBuckets(zone, today)
    val last = minOf(to, maxOf(YearMonth.from(today), from.plusMonths(SQUARE_MONTHS - 1)))
    return copy(from = last.minusMonths(SQUARE_MONTHS - 1), to = last).countedBuckets(zone, today)
}
