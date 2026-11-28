package com.yehor.finora.ui.analytics

import com.yehor.finora.designsystem.chart.WaterfallKind
import com.yehor.finora.domain.analytics.AccountFigures
import com.yehor.finora.domain.analytics.Period
import com.yehor.finora.domain.analytics.PeriodCalculator
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import com.yehor.finora.domain.analytics.Measure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class AccountFlowsTest {
    private val uah = CurrencyRegistry.get("UAH")
    private fun m(minor: Long) = Money(minor, uah)
    private val today = LocalDate.of(2026, 11, 27)

    private fun figures(
        start: Long = 21870_00, income: Long = 18400_00, expense: Long = 14959_45,
        tin: Long = 2000_00, tout: Long = 3000_00, initial: Long = 0, end: Long = 24310_55,
    ) = AccountFigures(uah, m(start), m(end), m(income), m(expense), m(tin), m(tout), m(initial))

    private fun month(y: Int, mo: Int) = PeriodCalculator.resolve(
        Period(PeriodKind.MONTH, LocalDate.of(y, mo, 15)), ZoneOffset.UTC, DayOfWeek.MONDAY,
    )

    @Test
    fun rowsInOrderWithoutEnd() {
        assertEquals(
            listOf(AccountFlow.START, AccountFlow.INCOME, AccountFlow.TRANSFERS_IN, AccountFlow.EXPENSES, AccountFlow.TRANSFERS_OUT),
            accountFlowRows(figures()).map { it.flow },
        )
    }

    @Test
    fun signs() {
        val rows = accountFlowRows(figures()).associateBy { it.flow }
        assertEquals(m(21870_00), rows.getValue(AccountFlow.START).money)
        assertEquals(m(18400_00), rows.getValue(AccountFlow.INCOME).money)
        assertEquals(m(-14959_45), rows.getValue(AccountFlow.EXPENSES).money)
        assertEquals(m(-3000_00), rows.getValue(AccountFlow.TRANSFERS_OUT).money)
    }

    @Test
    fun zeroFlowsDropped() {
        val flows = accountFlowRows(figures(income = 0, tin = 0)).map { it.flow }
        assertFalse(AccountFlow.INCOME in flows)
        assertFalse(AccountFlow.TRANSFERS_IN in flows)
    }

    @Test
    fun nothingMovedKeepsStartOnly() {
        val rows = accountFlowRows(figures(start = -500_00, income = 0, expense = 0, tin = 0, tout = 0, end = -500_00))
        assertEquals(listOf(AccountFlow.START), rows.map { it.flow })
        assertEquals(m(-500_00), rows.single().money)
    }

    @Test
    fun initialRowOnlyWhenNonZero() {
        val rows = accountFlowRows(figures(initial = 5000_00))
        assertEquals(AccountFlow.INITIAL, rows[1].flow)
        assertEquals(m(5000_00), rows[1].money)
        assertFalse(AccountFlow.INITIAL in accountFlowRows(figures()).map { it.flow })
    }

    @Test
    fun typesPerRow() {
        val byFlow = accountFlowRows(figures(initial = 1)).associate { it.flow to it.types }
        assertEquals(setOf(OperationType.INCOME), byFlow[AccountFlow.INCOME])
        assertEquals(setOf(OperationType.EXPENSE), byFlow[AccountFlow.EXPENSES])
        assertEquals(setOf(OperationType.TRANSFER), byFlow[AccountFlow.TRANSFERS_IN])
        assertEquals(setOf(OperationType.TRANSFER), byFlow[AccountFlow.TRANSFERS_OUT])
        for (f in listOf(AccountFlow.START, AccountFlow.INITIAL)) {
            assertEquals(emptySet<OperationType>(), byFlow[f])
        }
    }

    @Test
    fun categoryMeasure() {
        assertEquals(Measure.INCOME, AccountFlow.INCOME.categoryMeasure)
        assertEquals(Measure.EXPENSE, AccountFlow.EXPENSES.categoryMeasure)
        assertNull(AccountFlow.TRANSFERS_OUT.categoryMeasure)
        assertNull(AccountFlow.START.categoryMeasure)
    }

    @Test
    fun stepsInOrder() {
        val steps = accountSteps(figures())
        assertEquals(
            listOf(AccountFlow.START, AccountFlow.INCOME, AccountFlow.TRANSFERS_IN, AccountFlow.EXPENSES,
                AccountFlow.TRANSFERS_OUT, AccountFlow.END),
            steps.map { it.flow },
        )
        assertEquals(m(-14959_45), steps.first { it.flow == AccountFlow.EXPENSES }.money)
        assertEquals(m(-3000_00), steps.first { it.flow == AccountFlow.TRANSFERS_OUT }.money)
        assertEquals(WaterfallKind.TOTAL, steps.first().kind)
        assertEquals(WaterfallKind.DELTA, steps[1].kind)
        assertEquals(WaterfallKind.TOTAL, steps.last().kind)
    }

    @Test
    fun initialOnlyWhenNonZero() {
        val steps = accountSteps(figures(initial = 5000_00))
        assertEquals(AccountFlow.INITIAL, steps[1].flow)
        assertEquals(m(5000_00), steps[1].money)
    }

    @Test
    fun zeroFlowsStillListed() {
        val steps = accountSteps(figures(income = 0, tin = 0))
        assertEquals(m(0), steps.first { it.flow == AccountFlow.INCOME }.money)
        assertEquals(m(0), steps.first { it.flow == AccountFlow.TRANSFERS_IN }.money)
    }

    @Test
    fun negativeStart() {
        val s = accountSteps(figures(start = -500_00)).first()
        assertEquals(m(-500_00), s.money)
        assertEquals(WaterfallKind.TOTAL, s.kind)
    }

    @Test
    fun typesPerStep() {
        val byFlow = accountSteps(figures(initial = 1)).associate { it.flow to it.types }
        assertEquals(setOf(OperationType.INCOME), byFlow[AccountFlow.INCOME])
        assertEquals(setOf(OperationType.EXPENSE), byFlow[AccountFlow.EXPENSES])
        assertEquals(setOf(OperationType.TRANSFER), byFlow[AccountFlow.TRANSFERS_IN])
        assertEquals(setOf(OperationType.TRANSFER), byFlow[AccountFlow.TRANSFERS_OUT])
        for (f in listOf(AccountFlow.START, AccountFlow.INITIAL, AccountFlow.END)) {
            assertEquals(emptySet<OperationType>(), byFlow[f])
        }
    }

    @Test
    fun heroLabelNowWhenPeriodContainsToday() {
        assertEquals(HeroLabel.Now, heroLabel(month(2026, 11), today))
    }

    @Test
    fun heroLabelPastYear() {
        assertEquals(HeroLabel.On(LocalDate.of(2025, 10, 31)), heroLabel(month(2025, 10), today))
        assertEquals("31 Oct 2025", stepDateLabel(LocalDate.of(2025, 10, 31), today, Locale.ENGLISH))
    }

    @Test
    fun stepDateLabelCurrentYear() {
        assertEquals("1 Nov", stepDateLabel(LocalDate.of(2026, 11, 1), today, Locale.ENGLISH))
    }
}
