package com.yehor.finora.designsystem.component.input

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.YearMonth
import java.util.Locale

/** Android formats names with ICU, not the desktop JDK's CLDR data: check the Russian labels on the device. */
class CalendarLogicDeviceTest {
    private val ru = Locale.forLanguageTag("ru-RU")

    @Test
    fun weekdayLabelsRussian() {
        assertEquals(listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"), CalendarLogic.weekdayLabels(ru))
    }

    @Test
    fun monthTitleRussian() {
        assertEquals("Ноябрь 2026", CalendarLogic.monthTitle(YearMonth.of(2026, 11), ru))
    }
}
