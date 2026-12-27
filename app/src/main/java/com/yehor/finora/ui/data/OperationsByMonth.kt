package com.yehor.finora.ui.data

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class MonthCount(val month: YearMonth, val operations: Int)

/** As many columns of dots as a phone has room for. */
internal const val MONTHS_SHOWN = 34

/**
 * Every month from the first one with an operation to [today]'s, at most the [limit] latest. An operation dated later counts
 * in the last one.
 */
internal fun operationsByMonth(times: List<Long>, today: LocalDate, zone: ZoneId, limit: Int = MONTHS_SHOWN): List<MonthCount> {
    val last = YearMonth.from(today)
    val counts = times.groupingBy { minOf(YearMonth.from(Instant.ofEpochMilli(it).atZone(zone)), last) }.eachCount()
    val first = maxOf(counts.keys.minOrNull() ?: return emptyList(), last.minusMonths(limit - 1L))
    return (0..first.until(last, ChronoUnit.MONTHS)).map { first.plusMonths(it) }.map { MonthCount(it, counts[it] ?: 0) }
}
