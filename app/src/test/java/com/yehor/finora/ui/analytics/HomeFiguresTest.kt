package com.yehor.finora.ui.analytics

import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.analytics.BucketUnit
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.analytics.CurrencyScope
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.NativeRow
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.analytics.PeriodState
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.EstimateBasis
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What Home says about spending besides the totals. The month has 31 days and ten of them have passed. */
class HomeFiguresTest {

    private val usd = CurrencyRegistry.get("USD")
    private val eur = CurrencyRegistry.get("EUR")
    private val today = LocalDate.of(2026, 12, 10)
    private val month = HomePeriod.current(HomeMode.DAYS, today)

    private fun spent(minor: Long, converted: Boolean = false) =
        Cell(Estimate(minor, usd, EstimateBasis(converted, hasOutdatedRate = false)), 1, emptySet(), overflowed = false, oldestFetchedAt = null)

    private val noRate = Cell(null, 1, setOf(eur), overflowed = false, oldestFetchedAt = null)

    /** Amounts by the day of the month, the others are quiet. */
    private fun days(vararg cells: Pair<Int, Cell>): List<Cell> = cells.toMap().let { map -> List(31) { map[it + 1] ?: Cell.NONE } }

    private fun figures(spent: List<Cell>, before: Cell = Cell.NONE, categories: CategoryReport = report(), period: HomePeriod = month) =
        homeFigures(period, today, ZoneOffset.UTC, usd, spent, before, categories)

    private fun report(vararg rows: Pair<Long?, Long>, categories: List<Category> = emptyList()): CategoryReport {
        val state = PeriodState.preset(PeriodKind.MONTH)
        val env = AnalyticsEnv(
            periodState = state,
            period = state.resolve(today, ZoneOffset.UTC, DayOfWeek.MONDAY),
            today = today,
            zone = ZoneOffset.UTC,
            firstDayOfWeek = DayOfWeek.MONDAY,
            accounts = emptyList(),
            layout = AccountLayout(),
            categories = categories,
            tags = emptyList(),
            table = RateTable.EMPTY,
            display = usd,
            now = 0L,
        )
        val native = rows.map { (id, minor) -> NativeRow(id, Money(minor, usd), 1) }
        return ReportBuilder.category(env, CurrencyScope.Display(usd), Measure.EXPENSE, Rows.Ok(native), null, emptyList())
    }

    private fun category(id: Long, name: String, parent: Long? = null) = Category(id, name, null, id, CategoryType.EXPENSE, parent, 0)

    @Test
    fun `average and change are about the days that have passed`() {
        val figures = figures(days(2 to spent(60_000), 9 to spent(40_000)), before = spent(80_000))
        assertEquals(Estimate(10_000, usd, EstimateBasis.NATIVE), figures.average)
        assertEquals(25, figures.change)
        assertEquals(8, figures.quiet)
        assertEquals(BucketUnit.DAY, figures.unit)
        assertFalse(figures.approx)
    }

    @Test
    fun `a change needs something to compare with`() {
        assertNull(figures(days(1 to spent(100_000)), before = Cell.NONE).change)
        assertNull(figures(days(1 to spent(100_000)), before = spent(0)).change)
        assertNull(figures(days(), before = Cell.NONE).change)
        assertNull("no rate for the month before", figures(days(1 to spent(100_000)), before = noRate).change)
        assertEquals(-100, figures(days(), before = spent(80_000)).change)
    }

    @Test
    fun `a change too large to say is not said`() = assertNull(figures(days(1 to spent(Long.MAX_VALUE)), before = spent(1)).change)

    @Test
    fun `nothing spent`() {
        val figures = figures(days())
        assertEquals(0L, figures.average?.amountMinor)
        assertEquals(10, figures.quiet)
        assertNull(figures.peak)
        assertEquals(emptyList<TopCategory>(), figures.top)
    }

    @Test
    fun `of two equal days the earlier one is the peak`() =
        assertEquals(2, figures(days(3 to spent(500), 5 to spent(400), 7 to spent(500))).peak)

    @Test
    fun `the average is in whole units, half up`() {
        assertEquals(17_800L, figures(days(4 to spent(177_700))).average?.amountMinor)
        assertEquals(17_800L, figures(days(4 to spent(177_500))).average?.amountMinor)
        assertEquals(17_700L, figures(days(4 to spent(177_499))).average?.amountMinor)
    }

    @Test
    fun `a day without a rate leaves out what needs every day`() {
        val figures = figures(days(2 to spent(60_000), 4 to noRate), before = spent(80_000))
        assertNull(figures.average)
        assertNull(figures.quiet)
        assertNull(figures.change)
        assertEquals(listOf(0L, 60_000L, 0L, null, 0L), figures.spent.take(5))
        assertEquals(1, figures.peak)
    }

    @Test
    fun `days after today have no amount`() {
        val figures = figures(days(1 to spent(500), 20 to spent(900)))
        assertEquals(31, figures.spent.size)
        assertTrue(figures.spent.take(10).none { it == null })
        assertTrue(figures.spent.drop(10).all { it == null })
        assertEquals("nor do they count", 0, figures.peak)
    }

    @Test
    fun `a sum that does not fit has no average`() {
        val figures = figures(days(1 to spent(Long.MAX_VALUE), 2 to spent(Long.MAX_VALUE)), before = spent(80_000))
        assertNull(figures.average)
        assertNull(figures.change)
    }

    @Test
    fun `the three largest categories, in the order of Reports`() {
        val categories = listOf(
            category(1, "Food"), category(2, "Groceries", parent = 1), category(3, "Home"), category(4, "Travel"), category(5, "Fun"), category(6, "Pets"),
        )
        val report = report(1L to 1_000, 2L to 2_800, 3L to 2_300, 4L to 1_300, 5L to 1_300, 6L to 600, null to 700, categories = categories)
        val top = figures(days(1 to spent(10_000)), categories = report).top
        assertEquals(listOf("Food" to 38, "Home" to 23, "Fun" to 13), top.map { it.name to it.percent })
        assertEquals(listOf(3_800L, 2_300L, 1_300L), top.map { it.amount.amountMinor })
        assertEquals(listOf(1L, 3L, 5L), top.map { it.color })
    }

    @Test
    fun `spending without a category is not a category, but it counts`() {
        val top = figures(days(1 to spent(10_000)), categories = report(null to 9_000, 1L to 1_000, categories = listOf(category(1, "Food")))).top
        assertEquals(listOf("Food" to 10), top.map { it.name to it.percent })
    }

    @Test
    fun `converted amounts are approximate`() = assertTrue(figures(days(1 to spent(500), 2 to spent(500, converted = true))).approx)

    /** February 2025 to December 2026: the square has the last twelve months, the figures all that have begun. */
    @Test
    fun `a long period is cut in the square only`() {
        val long = HomePeriod(HomeMode.MONTHS, YearMonth.of(2025, 2), YearMonth.of(2026, 12))
        val cells = List(23) { if (it == 0) spent(2_300_000) else if (it == 12) spent(300) else Cell.NONE }
        val figures = figures(cells, period = long)
        assertEquals(BucketUnit.MONTH, figures.unit)
        assertEquals(LocalDate.of(2026, 1, 1), figures.buckets.first().fromDate)
        assertEquals(listOf(0L, 300L), figures.spent.take(2))
        assertEquals(12, figures.spent.size)
        assertEquals(1, figures.peak)
        assertEquals(100_000L, figures.average?.amountMinor)
        assertEquals(21, figures.quiet)
    }
}
