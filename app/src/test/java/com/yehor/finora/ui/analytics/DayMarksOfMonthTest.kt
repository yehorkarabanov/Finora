package com.yehor.finora.ui.analytics

import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.EstimateBasis
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which days of a month have a dot. */
class DayMarksOfMonthTest {
    private val pln = CurrencyRegistry.get("PLN")
    private val usd = CurrencyRegistry.get("USD")
    private val may = YearMonth.of(2026, 5)
    private val nothing = Cell(null, 0, emptySet(), false, null)

    @Test
    fun `a day whose spending has no rate still has the weakest dot`() {
        val spent = Cell(Estimate(10_000, pln, EstimateBasis.NATIVE), 1, emptySet(), false, null)
        val unknown = Cell(Estimate(10_000, pln, EstimateBasis.NATIVE), 2, setOf(usd), false, null)
        val marks = dayMarksOf(may, listOf(nothing, spent, unknown))
        assertEquals(setOf(may.atDay(2), may.atDay(3)), marks.keys)
        assertEquals(1f, marks.getValue(may.atDay(2)), 0f)
        assertTrue(marks.getValue(may.atDay(3)) in 0.29f..0.31f)
    }

    @Test
    fun `also when there is nothing else in the month`() =
        assertEquals(setOf(may.atDay(2)), dayMarksOf(may, listOf(nothing, Cell(null, 1, setOf(usd), false, null))).keys)
}
