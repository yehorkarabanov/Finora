package com.yehor.finora.ui.operations

import com.yehor.finora.designsystem.component.sheet.DateRangeResult
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class TransactionsDateRangeTest {
    private val today = LocalDate.of(2026, 11, 25)
    private fun nov(day: Int) = LocalDate.of(2026, 11, day)

    @Test
    fun noFilterOpensOnThisMonth() {
        val november = YearMonth.of(2026, 11)
        assertEquals(DateRangeResult.Months(november, november), customRangeInitial(null, null, today))
    }

    @Test
    fun fromOnlyRunsToToday() {
        assertEquals(DateRangeResult.Days(nov(3), nov(25)), customRangeInitial(nov(3), null, today))
    }

    @Test
    fun toOnlyIsOneDay() {
        assertEquals(DateRangeResult.Days(nov(9), nov(9)), customRangeInitial(null, nov(9), today))
    }

    @Test
    fun presetEndInFutureClamped() {
        assertEquals(DateRangeResult.Days(nov(1), nov(25)), customRangeInitial(nov(1), nov(30), today))
    }

    @Test
    fun monthsFilterMatchesThisMonthPreset() {
        val november = YearMonth.of(2026, 11)
        assertEquals(
            startOfDayMillis(nov(1)) to endExclusiveMillis(nov(30)),
            filterRange(DateRangeResult.Months(november, november)),
        )
    }

    @Test
    fun daysFilterIsInclusive() {
        assertEquals(endExclusiveMillis(nov(9)), filterRange(DateRangeResult.Days(nov(3), nov(9))).second)
    }
}
