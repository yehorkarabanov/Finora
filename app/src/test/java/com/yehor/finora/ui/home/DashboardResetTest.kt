package com.yehor.finora.ui.home

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.AnalyticsClock
import com.yehor.finora.data.repo.AnalyticsRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.RecurringRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.settings.ResolvedDisplayCurrency
import com.yehor.finora.ui.analytics.AnalyticsEnvironment
import com.yehor.finora.ui.analytics.DashboardViewModel
import com.yehor.finora.ui.analytics.HomeMode
import com.yehor.finora.ui.analytics.HomePeriod
import com.yehor.finora.ui.events.noEvents
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardResetTest {
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 11, 20)
    private val default = HomePeriod.current(HomeMode.DAYS, today)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun account(id: Long): AccountWithBalance {
        val usd = CurrencyRegistry.get("USD")
        return AccountWithBalance(
            Account(id, "a$id", usd, AccountType.CASH, null, null, null, AccountStatus.ACTIVE, 0),
            Balance.Value(Money(0, usd)),
        )
    }

    @Test
    fun stateCarriesFirstDate() = runTest {
        val vm = newViewModel()
        vm.state.onEach { }.launchIn(backgroundScope)
        assertEquals(LocalDate.of(2023, 4, 2), vm.state.first { !it.loading }.firstDate)
    }

    private fun newViewModel(): DashboardViewModel {
        val clock = mockk<AnalyticsClock> {
            every { days() } returns flowOf(today)
            every { now() } returns today.atStartOfDay(zone).toInstant().toEpochMilli()
            every { zone() } returns zone
            every { firstDayOfWeek() } returns DayOfWeek.MONDAY
        }
        val accounts = mockk<AccountRepository> {
            every { observeAll() } returns flowOf(listOf(account(7), account(8)))
            every { observeLayout() } returns flowOf(AccountLayout())
        }
        val categories = mockk<CategoryRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val tags = mockk<TagRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val rates = mockk<RateRepository> { every { observeTable() } returns flowOf(RateTable.EMPTY) }
        val settings = mockk<SettingsRepository> {
            every { displayCurrency } returns flowOf(ResolvedDisplayCurrency(CurrencyRegistry.get("USD"), true))
        }
        val analytics = mockk<AnalyticsRepository> {
            every { observeByBucket(any(), any(), any()) } returns flowOf(emptyList())
            every { observeByCategory(any(), any()) } returns flowOf(emptyList())
        }
        val transactions = mockk<TransactionRepository> {
            every { observeRecent(any(), any()) } returns flowOf(emptyList())
            every { observeFirstDate() } returns flowOf(LocalDate.of(2023, 4, 2))
        }
        val recurring = mockk<RecurringRepository> {
            every { observeSchedules() } returns flowOf(emptyList())
            every { issues } returns MutableStateFlow(emptyMap())
        }
        val environment = AnalyticsEnvironment(clock, accounts, categories, tags, rates, settings)
        return DashboardViewModel(environment, analytics, SavedStateHandle(), transactions, recurring, noEvents())
    }

    @Test
    fun resetToDefaultFromChangedStateReturnsSnapshotAndStateEqualsFreshStart() = runTest {
        val vm = newViewModel()
        vm.state.onEach { }.launchIn(backgroundScope)
        vm.setHomeMode(HomeMode.MONTHS)
        vm.setExcludedAccounts(setOf(7))
        assertEquals(setOf(7L), vm.state.first { it.excludedAccountIds.isNotEmpty() }.excludedAccountIds)

        assertNotNull(vm.resetToDefault())

        assertEquals(default, vm.homePeriod.value)
        assertEquals(emptySet<Long>(), vm.state.first { !it.loading }.excludedAccountIds)
        assertEquals(newViewModel().homePeriod.value, vm.homePeriod.value)
    }

    @Test
    fun restoreReturnsThePreviousState() = runTest {
        val vm = newViewModel()
        vm.state.onEach { }.launchIn(backgroundScope)
        vm.setHomeMode(HomeMode.MONTHS)
        vm.setExcludedAccounts(setOf(7))
        val changed = vm.homePeriod.value
        val snapshot = vm.resetToDefault()!!

        vm.restore(snapshot)

        assertEquals(changed, vm.homePeriod.value)
        assertEquals(setOf(7L), vm.state.first { it.excludedAccountIds.isNotEmpty() }.excludedAccountIds)
    }

    @Test
    fun chartReplayCacheIsPerPeriod() = runTest {
        val vm = newViewModel()
        val p1 = default
        val p2 = default.shifted(-1)

        vm.chart(p1).first()

        assertTrue(vm.chart(p1).replayCache.isNotEmpty())
        assertTrue(vm.chart(p2).replayCache.isEmpty())
    }

    @Test
    fun resetToDefaultFromDefaultReturnsNullAndEmitsNothing() = runTest {
        val vm = newViewModel()
        vm.state.onEach { }.launchIn(backgroundScope)
        vm.homePeriod.test {
            assertEquals(default, awaitItem())
            assertNull(vm.resetToDefault())
            expectNoEvents()
        }
    }
}
