package com.yehor.finora.ui.analytics

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.AnalyticsClock
import com.yehor.finora.data.repo.AnalyticsRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.analytics.PeriodState
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.settings.ResolvedDisplayCurrency
import com.yehor.finora.ui.navigation.StatisticsPreset
import io.mockk.every
import io.mockk.mockk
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class StatisticsResetTest {
    private val today = LocalDate.of(2026, 11, 20)
    private val zone = ZoneId.of("UTC")
    private val last30Days = PeriodState.custom(LocalDate.of(2026, 10, 22), today)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun newViewModel(): StatisticsViewModel {
        val clock = mockk<AnalyticsClock> {
            every { days() } returns flowOf(today)
            every { now() } returns today.atStartOfDay(zone).toInstant().toEpochMilli()
            every { zone() } returns zone
            every { firstDayOfWeek() } returns DayOfWeek.MONDAY
        }
        val usd = CurrencyRegistry.get("USD")
        val accounts = mockk<AccountRepository> {
            every { observeLayout() } returns flowOf(AccountLayout())
            every { observeAll() } returns flowOf(
                listOf(7L, 8L).map {
                    AccountWithBalance(
                        Account(it, "a$it", usd, AccountType.CASH, null, null, null, AccountStatus.ACTIVE, 0),
                        Balance.Value(Money(0, usd)),
                    )
                },
            )
        }
        val categories = mockk<CategoryRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val tags = mockk<TagRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val rates = mockk<RateRepository> { every { observeTable() } returns flowOf(RateTable.EMPTY) }
        val settings = mockk<SettingsRepository> {
            every { displayCurrency } returns flowOf(ResolvedDisplayCurrency(CurrencyRegistry.get("USD"), true))
        }
        val analytics = mockk<AnalyticsRepository> {
            every { observeByCategory(any(), any()) } returns flowOf(emptyList())
            every { observeByAccount(any(), any()) } returns flowOf(emptyList())
            every { observeByTag(any(), any()) } returns flowOf(emptyList())
            every { observeByBucket(any(), any(), any()) } returns flowOf(emptyList())
        }
        val environment = AnalyticsEnvironment(clock, accounts, categories, tags, rates, settings)
        return StatisticsViewModel(
            StatisticsPreset(StatsTab.EXPENSES),
            SavedStateHandle(),
            environment,
            analytics,
            mockk<TransactionRepository>(relaxed = true) { every { observeFirstDate() } returns flowOf(null) },
        )
    }

    private fun StatisticsViewModel.change() {
        setTagMeasure(Measure.INCOME)
        toggleTag(5)
        selectTab(StatsTab.INCOME)
        setExcludedAccounts(setOf(7))
        setCompare(true)
        enter(3)
        selectPeriod(PeriodKind.YEAR)
        shiftPeriod(-1)
    }

    private suspend fun StatisticsViewModel.periodState(): PeriodState? = state.first { it.env != null }.env?.periodState

    @Test
    fun resetToDefaultFromChangedStateReturnsSnapshotAndStateEqualsFreshStart() = runTest {
        val vm = newViewModel()
        vm.state.onEach { }.launchIn(backgroundScope)
        vm.change()

        assertNotNull(vm.resetToDefault())

        val fresh = newViewModel()
        fresh.state.onEach { }.launchIn(backgroundScope)
        assertEquals(fresh.state.first { it.env != null }.controls, vm.state.first { it.env != null }.controls)
        assertEquals(StatsControls(), vm.state.first { it.env != null }.controls)
        assertEquals(last30Days, vm.periodState())
    }

    @Test
    fun freshStartShowsTheLast30Days() = runTest {
        val vm = newViewModel()
        vm.state.onEach { }.launchIn(backgroundScope)
        assertEquals(last30Days, vm.periodState())
    }

    @Test
    fun restoreReturnsThePreviousState() = runTest {
        val vm = newViewModel()
        vm.state.onEach { }.launchIn(backgroundScope)
        vm.change()
        val snapshot = vm.resetToDefault()!!

        vm.restore(snapshot)

        // The state is back: resetting again yields the very same snapshot (controls and own period).
        assertEquals(snapshot, vm.resetToDefault())
    }

    @Test
    fun resetToDefaultFromDefaultReturnsNullAndEmitsNothing() = runTest {
        val vm = newViewModel()
        vm.state.onEach { }.launchIn(backgroundScope)
        vm.state.first { it.env != null }
        vm.state.test {
            awaitItem()
            assertNull(vm.resetToDefault())
            expectNoEvents()
        }
    }
}
