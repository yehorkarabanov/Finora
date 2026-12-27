package com.yehor.finora.ui.analytics

import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.AnalyticsClock
import com.yehor.finora.data.repo.AnalyticsRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.analytics.Bucket
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.NativeRow
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.settings.ResolvedDisplayCurrency
import com.yehor.finora.domain.operation.TransactionFilter
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What each day of a month cost. */
class SpendingDaysTest {
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 12, 27)
    private val month = YearMonth.of(2026, 11)
    private val usd = CurrencyRegistry.get("USD")
    private val asked = slot<TransactionFilter>()
    private val buckets = slot<List<Bucket>>()
    private val analytics = mockk<AnalyticsRepository>()

    private fun days(vararg rows: NativeRow): SpendingDays {
        val clock = mockk<AnalyticsClock> {
            every { days() } returns flowOf(today)
            every { now() } returns today.atStartOfDay(zone).toInstant().toEpochMilli()
            every { zone() } returns zone
            every { firstDayOfWeek() } returns DayOfWeek.MONDAY
        }
        val accounts = mockk<AccountRepository> {
            every { observeLayout() } returns flowOf(AccountLayout())
            every { observeAll() } returns flowOf(emptyList())
        }
        val categories = mockk<CategoryRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val tags = mockk<TagRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val rates = mockk<RateRepository> { every { observeTable() } returns flowOf(RateTable.EMPTY) }
        val settings = mockk<SettingsRepository> { every { displayCurrency } returns flowOf(ResolvedDisplayCurrency(usd, true)) }
        every { analytics.observeByBucket(capture(asked), any(), capture(buckets)) } returns flowOf(rows.toList())
        return SpendingDays(AnalyticsEnvironment(clock, accounts, categories, tags, rates, settings), analytics)
    }

    @Test
    fun `a month has a cell for each of its days`() = runTest {
        val cells = days(NativeRow(4, Money(1_200, usd), 1)).observe(month).first()
        assertEquals(30, cells.size)
        assertEquals(1_200L, cells[4].exactMinor())
        assertEquals("a quiet day", 0L, cells[5].exactMinor())
        assertEquals(LocalDate.of(2026, 11, 5), buckets.captured[4].fromDate)
    }

    /** The part of others in a shared purchase is left out where expenses are counted, so this must ask for just that. */
    @Test
    fun `it counts my expenses, on the accounts asked for`() = runTest {
        days().observe(month, setOf(7)).first()
        assertEquals(setOf(7L), asked.captured.accountIds)
        verify { analytics.observeByBucket(any(), Measure.EXPENSE, any()) }
    }

    @Test
    fun `a day in a currency without a rate is not known, the others are`() = runTest {
        val cells = days(NativeRow(0, Money(500, CurrencyRegistry.get("EUR")), 1), NativeRow(1, Money(700, usd), 1)).observe(month).first()
        assertNull(cells[0].exactMinor())
        assertEquals(700L, cells[1].exactMinor())
    }
}
