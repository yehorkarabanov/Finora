package com.yehor.finora.ui.analytics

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
    fun paidForOthersStandsBetweenExpensesAndTransfers() {
        val card = figures(start = 3000_00, income = 0, expense = 100_00, tin = 50_00, tout = 0, end = 2805_00)
            .copy(paidForOthers = m(145_00), paidForOthersCount = 2)
        assertEquals(
            listOf(AccountFlow.START to 3000_00L, AccountFlow.TRANSFERS_IN to 50_00L, AccountFlow.EXPENSES to -100_00L, AccountFlow.PAID_FOR_OTHERS to -145_00L),
            accountFlowRows(card).map { it.flow to it.money.amountMinor },
        )
        assertEquals(2, accountFlowRows(card).last().count)
        val debt = figures(start = 0, income = 0, expense = 0, tin = 0, tout = 50_00, end = 35_00)
            .copy(paidForAccount = m(85_00), paidForAccountCount = 2)
        assertEquals(
            listOf(AccountFlow.START to 0L, AccountFlow.PAID_FOR_ACCOUNT to 85_00L, AccountFlow.TRANSFERS_OUT to -50_00L),
            accountFlowRows(debt).map { it.flow to it.money.amountMinor },
        )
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
