package com.yehor.finora.ui.analytics

import androidx.lifecycle.SavedStateHandle
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.AnalyticsClock
import com.yehor.finora.data.repo.AnalyticsRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountDetail
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.settings.ResolvedDisplayCurrency
import com.yehor.finora.ui.navigation.AccountAnalytics
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import com.yehor.finora.domain.account.AccountLayout

@OptIn(ExperimentalCoroutinesApi::class)
class AccountAnalyticsFirstDateTest {
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 11, 20)
    private val usd = CurrencyRegistry.get("USD")
    private val account = Account(7, "a7", usd, AccountType.CASH, null, null, null, AccountStatus.ACTIVE, 0)
    private val transactions = mockk<TransactionRepository> {
        every { observeRecent(any(), any()) } returns flowOf(emptyList())
        every { observeAccountFirstDate(7) } returns flowOf(LocalDate.of(2019, 3, 3))
        every { observeFirstDate() } returns flowOf(LocalDate.of(2015, 1, 1))
    }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun newViewModel(): AccountAnalyticsViewModel {
        val clock = mockk<AnalyticsClock> {
            every { days() } returns flowOf(today)
            every { now() } returns today.atStartOfDay(zone).toInstant().toEpochMilli()
            every { zone() } returns zone
            every { firstDayOfWeek() } returns DayOfWeek.MONDAY
        }
        val accounts = mockk<AccountRepository> {
            every { observeLayout() } returns flowOf(AccountLayout())
            every { observeAll() } returns flowOf(listOf(AccountWithBalance(account, Balance.Value(Money(0, usd)))))
            every { observe(7) } returns flowOf(AccountDetail(account, Balance.Value(Money(0, usd)), null, null))
        }
        val categories = mockk<CategoryRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val tags = mockk<TagRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val rates = mockk<RateRepository> { every { observeTable() } returns flowOf(RateTable.EMPTY) }
        val settings = mockk<SettingsRepository> {
            every { displayCurrency } returns flowOf(ResolvedDisplayCurrency(usd, true))
        }
        val analytics = mockk<AnalyticsRepository> {
            every { observeAccountFigures(7, any()) } returns flowOf(null)
            every { observeBalanceSeries(7L, any<List<com.yehor.finora.domain.analytics.Bucket>>()) } returns flowOf(emptyList())
            every { observeByCategory(any(), any()) } returns flowOf(emptyList())
        }
        val environment = AnalyticsEnvironment(clock, accounts, categories, tags, rates, settings)
        return AccountAnalyticsViewModel(AccountAnalytics(accountId = 7), SavedStateHandle(), environment, analytics, accounts, transactions)
    }

    @Test
    fun loadedCarriesAccountFirstDate() = runTest {
        val vm = newViewModel()
        vm.state.onEach { }.launchIn(backgroundScope)
        val loaded = vm.state.first { it is AccountAnalyticsUiState.Loaded } as AccountAnalyticsUiState.Loaded
        assertEquals(LocalDate.of(2019, 3, 3), loaded.firstDate)
        verify(exactly = 0) { transactions.observeFirstDate() }
    }
}
