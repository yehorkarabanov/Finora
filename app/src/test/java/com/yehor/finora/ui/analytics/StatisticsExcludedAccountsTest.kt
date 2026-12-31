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
import com.yehor.finora.domain.account.AccountGroup
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionFilter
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
import org.junit.Before
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class StatisticsExcludedAccountsTest {
    private val usd = CurrencyRegistry.get("USD")
    private val filters = mutableListOf<TransactionFilter>()

    private val layout =
        AccountLayout(listOf(AccountGroup.DEBTS, AccountGroup.ACCOUNTS), settledIds = setOf(2), balances = (1L..3L).associateWith { Balance.Value(Money(0, usd)) })

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun account(id: Long, status: AccountStatus) = AccountWithBalance(
        Account(id, "a$id", usd, AccountType.CASH, null, null, null, status, 0),
        Balance.Value(Money(0, usd)),
    )

    private fun newViewModel(savedState: SavedStateHandle = SavedStateHandle()): StatisticsViewModel {
        val clock = mockk<AnalyticsClock> {
            every { days() } returns flowOf(LocalDate.of(2026, 11, 20))
            every { now() } returns 0L
            every { zone() } returns ZoneId.of("UTC")
            every { firstDayOfWeek() } returns DayOfWeek.MONDAY
        }
        val accounts = mockk<AccountRepository> {
            every { observeAll() } returns flowOf(
                listOf(account(1, AccountStatus.ACTIVE), account(2, AccountStatus.ACTIVE), account(3, AccountStatus.ARCHIVED)),
            )
            every { observeLayout() } returns flowOf(layout)
        }
        val categories = mockk<CategoryRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val tags = mockk<TagRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val rates = mockk<RateRepository> { every { observeTable() } returns flowOf(RateTable.EMPTY) }
        val settings = mockk<SettingsRepository> {
            every { displayCurrency } returns flowOf(ResolvedDisplayCurrency(usd, true))
        }
        val analytics = mockk<AnalyticsRepository> {
            every { observeByCategory(capture(filters), any()) } returns flowOf(emptyList())
            every { observeByAccount(any(), any()) } returns flowOf(emptyList())
            every { observeByTag(any(), any()) } returns flowOf(emptyList())
            every { observeByBucket(any(), any(), any()) } returns flowOf(emptyList())
        }
        return StatisticsViewModel(
            StatisticsPreset(StatsTab.EXPENSES),
            savedState,
            AnalyticsEnvironment(clock, accounts, categories, tags, rates, settings),
            analytics,
            mockk<TransactionRepository>(relaxed = true) { every { observeFirstDate() } returns flowOf(null) },
        )
    }

    private suspend fun kotlinx.coroutines.test.TestScope.started(vm: StatisticsViewModel): StatisticsViewModel {
        vm.state.onEach { }.launchIn(backgroundScope)
        vm.state.first { it.env != null }
        return vm
    }

    @Test fun nothingExcludedQueriesAllAccounts() = runTest {
        started(newViewModel())
        assertEquals(emptySet<Long>(), filters.last().accountIds)
    }

    @Test fun excludingOneKeepsArchivedAccounts() = runTest {
        val vm = started(newViewModel())
        vm.setExcludedAccounts(setOf(1))
        assertEquals(setOf(2L, 3L), filters.last().accountIds)
    }

    /** Hiding a settled debt from the list must not take it out of the numbers. */
    @Test fun aSettledDebtStaysInTheFilterAndTheLayoutArrives() = runTest {
        val vm = started(newViewModel())
        val env = vm.state.value.env!!
        assertEquals(layout, env.layout)
        assertEquals(listOf(1L, 2L, 3L), env.allAccounts.map { it.id })
        vm.setExcludedAccounts(setOf(1))
        assertEquals("account 2 is the settled one", setOf(2L, 3L), filters.last().accountIds)
    }

    @Test fun excludedSurvivesSavedState() = runTest {
        val handle = SavedStateHandle()
        val vm = started(newViewModel(handle))
        vm.setExcludedAccounts(setOf(1))
        assertEquals("1", handle.get<String>("stats_excluded_accounts"))

        val restored = started(newViewModel(handle))
        assertEquals(setOf(1L), restored.state.first { it.env != null }.controls.excludedAccountIds)
    }

    @Test fun oldIncludedKeyIsIgnored() = runTest {
        val vm = started(newViewModel(SavedStateHandle(mapOf("stats_accounts" to "1"))))
        assertEquals(emptySet<Long>(), vm.state.first { it.env != null }.controls.excludedAccountIds)
        assertEquals(emptySet<Long>(), filters.last().accountIds)
    }

    @Test fun excludingEveryAccountReadsAsAll() = runTest {
        val vm = started(newViewModel())
        vm.setExcludedAccounts(setOf(1, 2, 3))
        assertEquals(emptySet<Long>(), filters.last().accountIds)
    }
}
