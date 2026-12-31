package com.yehor.finora.ui.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecordedPeriodTest {
    private val zone = ZoneId.of("Europe/Kyiv")

    private fun at(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun days(from: Long, to: Long) = recordedPeriod(from, to, zone)?.days

    @Test
    fun `without operations there is no period`() {
        assertNull(recordedPeriod(null, null, zone))
        assertNull(recordedPeriod(at(2026, 1, 1), null, zone))
    }

    @Test
    fun `one day is one, from its first minute to its last`() {
        assertEquals(1, days(at(2026, 6, 9), at(2026, 6, 9)))
        assertEquals(1, days(at(2026, 6, 9, 0, 0), at(2026, 6, 9, 23, 59)))
    }

    @Test
    fun `both ends count, however little time is between them`() {
        assertEquals(2, days(at(2026, 6, 9, 23, 59), at(2026, 6, 10, 0, 0)))
        assertEquals(279, days(at(2025, 9, 4), at(2026, 6, 9)))
    }

    /** The clocks go forward on 29 March 2026 and back on 25 October. */
    @Test
    fun `a day of 23 or of 25 hours is a day`() {
        assertEquals(3, days(at(2026, 3, 28, 0, 0), at(2026, 3, 30, 0, 0)))
        assertEquals(3, days(at(2026, 10, 24, 23, 59), at(2026, 10, 26, 0, 0)))
    }

    /** It is still 31 December in UTC. */
    @Test
    fun `the days are those of the phone`() = assertEquals(LocalDate.of(2026, 1, 1), recordedPeriod(at(2026, 1, 1, 0, 30), at(2026, 1, 2), zone)?.from)
}
