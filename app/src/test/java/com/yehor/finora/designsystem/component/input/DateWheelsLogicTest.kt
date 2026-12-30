package com.yehor.finora.designsystem.component.input

import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DateWheelsLogicTest {
    private val today = LocalDate.of(2026, 12, 30)

    @Test
    fun aDayOfAShorterMonthIsItsLastOne() {
        assertEquals(LocalDate.of(2026, 2, 28), DateWheelsLogic.inMonth(YearMonth.of(2026, 2), 31, today))
        assertEquals(LocalDate.of(2024, 2, 29), DateWheelsLogic.inMonth(YearMonth.of(2024, 2), 31, null))
    }

    @Test
    fun noDateIsAfterTheLastAllowedOne() {
        assertEquals(today, DateWheelsLogic.withDay(LocalDate.of(2026, 12, 3), 31, today))
        assertEquals(today, DateWheelsLogic.inMonth(YearMonth.of(2027, 5), 4, today))
        assertTrue(DateWheelsLogic.isNoDay(YearMonth.of(2026, 12), 31, today))
        assertFalse(DateWheelsLogic.isNoDay(YearMonth.of(2026, 12), 30, today))
        assertTrue(DateWheelsLogic.isNoDay(YearMonth.of(2026, 11), 31, null))
        assertTrue(DateWheelsLogic.isNoMonth(YearMonth.of(2027, 1), today))
        assertFalse(DateWheelsLogic.isNoMonth(YearMonth.of(2026, 12), today))
    }

    @Test
    fun theLastSevenDaysAreNear() {
        assertTrue(DateWheelsLogic.isNear(today, today))
        assertTrue(DateWheelsLogic.isNear(today.minusDays(6), today))
        assertFalse(DateWheelsLogic.isNear(today.minusDays(7), today))
        assertFalse(DateWheelsLogic.isNear(today.plusDays(1), today))
    }

    @Test
    fun aDayOfAnotherYearSaysIt() {
        assertEquals("Mon, 28 Dec", DateWheelsLogic.dayLabel(LocalDate.of(2026, 12, 28), today, Locale.UK))
        assertEquals("14 Mar 2024", DateWheelsLogic.dayLabel(LocalDate.of(2024, 3, 14), today, Locale.UK))
        assertEquals("Пн, 28 дек", DateWheelsLogic.dayLabel(LocalDate.of(2026, 12, 28), today, Locale.forLanguageTag("ru")))
    }

    @Test
    fun aDayAndItsPlaceInTheListAgree() {
        val days = DayList(LocalDate.of(2000, 1, 1), today) { it.toString() }
        assertEquals(today, days.dateAt(days.lastIndex))
        assertEquals(days.lastIndex, days.placeOf(today))
        assertEquals("2024-02-29", days[days.placeOf(LocalDate.of(2024, 2, 29))])
    }
}
