package com.yehor.finora.ui.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class OperationsByMonthTest {
    private val zone = ZoneId.of("Europe/Kyiv")
    private val today = LocalDate.of(2026, 12, 27)

    private fun at(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun months(vararg times: Long) = operationsByMonth(times.toList(), today, zone)

    @Test
    fun `no operations, no months`() = assertEquals(emptyList<MonthCount>(), months())

    @Test
    fun `one today is one month`() = assertEquals(listOf(MonthCount(YearMonth.of(2026, 12), 1)), months(at(2026, 12, 27)))

    @Test
    fun `a month without any is in between`() =
        assertEquals(listOf(1, 0, 2), months(at(2026, 12, 3), at(2026, 10, 5), at(2026, 12, 1)).map { it.operations })

    @Test
    fun `of ten years the latest 34 months`() {
        val all = months(at(2016, 12, 5), at(2024, 3, 1), at(2026, 12, 1))
        assertEquals(34, all.size)
        assertEquals(MonthCount(YearMonth.of(2024, 3), 1), all.first())
    }

    /** It is still October in UTC. */
    @Test
    fun `the month is that of the phone`() = assertEquals(YearMonth.of(2026, 11), months(at(2026, 11, 1, 0, 30)).first().month)

    @Test
    fun `one dated later counts in the last month`() = assertEquals(listOf(MonthCount(YearMonth.of(2026, 12), 2)), months(at(2026, 12, 2), at(2027, 2, 2)))
}
