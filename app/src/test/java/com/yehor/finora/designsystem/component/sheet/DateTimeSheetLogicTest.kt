package com.yehor.finora.designsystem.component.sheet

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class DateTimeSheetLogicTest {
    private val now = LocalDateTime.of(2026, 11, 25, 14, 0)
    private fun nov(day: Int) = LocalDate.of(2026, 11, day)

    @Test
    fun laterTodayIsFuture() {
        assertTrue(isInFuture(nov(25), LocalTime.of(23, 59), now))
    }

    @Test
    fun sameMinuteIsNotFuture() {
        assertFalse(isInFuture(nov(25), LocalTime.of(14, 0), now.plusSeconds(30)))
    }

    @Test
    fun earlierDayLaterTimeIsFine() {
        assertFalse(isInFuture(nov(24), LocalTime.of(23, 59), now))
    }
}
