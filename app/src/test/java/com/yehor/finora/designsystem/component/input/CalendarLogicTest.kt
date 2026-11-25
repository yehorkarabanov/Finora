package com.yehor.finora.designsystem.component.input

import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SUNDAY
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarLogicTest {
    private val ru = Locale.forLanguageTag("ru-RU")
    private val nov = YearMonth.of(2026, 11)
    private fun nov(day: Int) = LocalDate.of(2026, 11, day)

    @Test fun weeksMondayFirst() {
        val weeks = CalendarLogic.weeks(nov, MONDAY)
        assertEquals(6, weeks.size)
        assertEquals(List(6) { null } + nov(1), weeks[0])
        assertEquals(listOf<LocalDate?>(nov(30)) + List(6) { null }, weeks[5])
    }

    @Test fun weeksSundayFirst() {
        val weeks = CalendarLogic.weeks(nov, SUNDAY)
        assertEquals(5, weeks.size)
        assertEquals(nov(1), weeks[0][0])
        assertEquals(listOf<LocalDate?>(nov(29), nov(30)) + List(5) { null }, weeks[4])
    }

    @Test fun firstDayOfWeekFollowsLocale() {
        assertEquals(MONDAY, CalendarLogic.firstDayOfWeek(ru))
        assertEquals(SUNDAY, CalendarLogic.firstDayOfWeek(Locale.US))
    }

    @Test fun weekdayLabelsRussian() =
        assertEquals(listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"), CalendarLogic.weekdayLabels(ru))

    @Test fun weekdayLabelsUs() =
        assertEquals(listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa"), CalendarLogic.weekdayLabels(Locale.US))

    @Test fun monthTitleRussian() = assertEquals("Ноябрь 2026", CalendarLogic.monthTitle(nov, ru))

    @Test fun monthTitleEnglish() = assertEquals("November 2026", CalendarLogic.monthTitle(nov, Locale.US))

    @Test fun tapRangeSecondTapSetsEnd() =
        assertEquals(CalendarMode.Range(nov(10), nov(14)), CalendarLogic.tapRange(CalendarMode.Range(nov(10), null), nov(14)))

    @Test fun tapRangeBeforeStartRestarts() =
        assertEquals(CalendarMode.Range(nov(8), null), CalendarLogic.tapRange(CalendarMode.Range(nov(10), null), nov(8)))

    @Test fun tapRangeSameDayIsOneDay() =
        assertEquals(CalendarMode.Range(nov(10), nov(10)), CalendarLogic.tapRange(CalendarMode.Range(nov(10), null), nov(10)))

    @Test fun tapRangeOnCompleteRangeRestarts() =
        assertEquals(CalendarMode.Range(nov(20), null), CalendarLogic.tapRange(CalendarMode.Range(nov(10), nov(14)), nov(20)))

    @Test fun futureNotSelectable() {
        assertFalse(CalendarLogic.isSelectable(nov(26), null, nov(25)))
        assertTrue(CalendarLogic.isSelectable(nov(25), null, nov(25)))
    }

    @Test fun monthBoundsWithMax() =
        assertEquals(YearMonth.of(2000, 1)..YearMonth.of(2026, 11), CalendarLogic.monthBounds(null, nov(25)))

    @Test fun monthBoundsDefault() =
        assertEquals(YearMonth.of(2000, 1)..YearMonth.of(2100, 12), CalendarLogic.monthBounds(null, null))

    @Test fun futureMonthDisabled() {
        assertFalse(CalendarLogic.isMonthSelectable(YearMonth.of(2026, 12), null, nov(25)))
        assertTrue(CalendarLogic.isMonthSelectable(nov, null, nov(25)))
    }

    @Test fun coerceClampsRangeEnd() =
        assertEquals(CalendarMode.Range(nov(1), nov(25)), CalendarLogic.coerce(CalendarMode.Range(nov(1), nov(30)), null, nov(25)))

    @Test fun coerceClampsSingle() =
        assertEquals(CalendarMode.Single(nov(25)), CalendarLogic.coerce(CalendarMode.Single(LocalDate.of(2027, 1, 1)), null, nov(25)))

    @Test fun daysInclusive() {
        assertEquals(1, CalendarLogic.days(nov(9), nov(9)))
        assertEquals(7, CalendarLogic.days(nov(3), nov(9)))
    }

    @Test fun initialMonthClamped() =
        assertEquals(nov, CalendarLogic.initialMonth(CalendarMode.Single(LocalDate.of(2030, 5, 1)), null, nov(25)))
}
