package com.yehor.finora.ui.home

import androidx.lifecycle.SavedStateHandle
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
import com.yehor.finora.domain.account.AccountGroup
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.analytics.NativeRow
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.settings.ResolvedDisplayCurrency
import com.yehor.finora.ui.analytics.AnalyticsEnvironment
import com.yehor.finora.ui.analytics.DashboardUiState
import com.yehor.finora.ui.analytics.DashboardViewModel
import com.yehor.finora.ui.events.noEvents
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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
class DashboardExcludedAccountsTest {
    private val usd = CurrencyRegistry.get("USD")
    private val recentFilters = mutableListOf<TransactionFilter>()
    private val accountList = MutableStateFlow(
        listOf(account(1, AccountStatus.ACTIVE), account(2, AccountStatus.ACTIVE), account(3, AccountStatus.ARCHIVED)),
    )

    private val layout = MutableStateFlow(AccountLayout())

    /** What Home's figures ask for, and what they get. */
    private val figureFilters = mutableListOf<TransactionFilter>()
    private var figureRows: Flow<List<NativeRow>> = flowOf(emptyList())

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun account(id: Long, status: AccountStatus) = AccountWithBalance(
        Account(id, "a$id", usd, AccountType.CASH, null, null, null, status, 0),
        Balance.Value(Money(0, usd)),
    )

    private fun newViewModel(): DashboardViewModel {
        val clock = mockk<AnalyticsClock> {
            every { days() } returns flowOf(LocalDate.of(2026, 11, 20))
            every { now() } returns 0L
            every { zone() } returns ZoneId.of("UTC")
            every { firstDayOfWeek() } returns DayOfWeek.MONDAY
        }
        val accounts = mockk<AccountRepository> {
            every { observeAll() } returns accountList
            every { observeLayout() } returns layout
        }
        val categories = mockk<CategoryRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val tags = mockk<TagRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val rates = mockk<RateRepository> { every { observeTable() } returns flowOf(RateTable.EMPTY) }
        val settings = mockk<SettingsRepository> {
            every { displayCurrency } returns flowOf(ResolvedDisplayCurrency(usd, true))
        }
        val analytics = mockk<AnalyticsRepository> {
            every { observeByBucket(any(), any(), any()) } returns flowOf(emptyList())
            every { observeByCategory(capture(figureFilters), any()) } answers { figureRows }
        }
        val transactions = mockk<TransactionRepository> {
            every { observeRecent(capture(recentFilters), any()) } returns flowOf(emptyList())
            every { observeFirstDate() } returns flowOf(null)
        }
        val recurring = mockk<RecurringRepository> {
            every { observeSchedules() } returns flowOf(emptyList())
            every { issues } returns MutableStateFlow(emptyMap())
        }
        return DashboardViewModel(
            AnalyticsEnvironment(clock, accounts, categories, tags, rates, settings),
            analytics,
            SavedStateHandle(),
            transactions,
            recurring,
            noEvents(),
        )
    }

    private suspend fun TestScope.started(inWidgets: Boolean = false): DashboardViewModel {
        val vm = newViewModel()
        vm.state.onEach { }.launchIn(backgroundScope)
        if (inWidgets) vm.figures.onEach { }.launchIn(backgroundScope)
        vm.state.first { !it.loading }
        runCurrent()
        return vm
    }

    /** Account 3 is archived: what it paid is still spent, as in Statistics. */
    @Test fun excludingOneQueriesAllTheOthers() = runTest {
        val vm = started()
        vm.setExcludedAccounts(setOf(1))
        assertEquals(setOf(2L, 3L), recentFilters.last().accountIds)
        assertEquals(setOf(2L, 3L), vm.state.value.accountFilterIds)
        assertEquals(setOf(1L), vm.state.value.excludedAccountIds)
    }

    @Test fun theFiguresAreReadOnlyForThoseWhoShowThem() = runTest {
        val vm = started()
        vm.shiftHome(-1)
        assertEquals(emptyList<TransactionFilter>(), figureFilters)
        vm.figures.onEach { }.launchIn(backgroundScope)
        runCurrent()
        assertNotNull(vm.figures.value)
        assertEquals("this period and the one before", 2, figureFilters.size)
    }

    @Test fun theFiguresAreAboutTheSameAccounts() = runTest {
        val vm = started(inWidgets = true)
        vm.setExcludedAccounts(setOf(1))
        assertEquals("this period and the one before", listOf(setOf(2L, 3L), setOf(2L, 3L)), figureFilters.takeLast(2).map { it.accountIds })
    }

    @Test fun homeDoesNotWaitForItsFigures() = runTest {
        figureRows = emptyFlow()
        assertNull(started(inWidgets = true).figures.value)
    }

    @Test fun theLastFiguresStayWhileTheNextOnesLoad() = runTest {
        val vm = started(inWidgets = true)
        val period = vm.state.value.homePeriod
        val figures = vm.figures.value
        assertNotNull(figures)
        figureRows = emptyFlow()
        vm.shiftHome(-1)
        assertEquals("the page has turned", period?.shifted(-1), vm.state.value.homePeriod)
        assertEquals(figures, vm.figures.value)
    }

    @Test fun oneAccountIsEnoughForATransfer() {
        assertEquals(false, DashboardUiState().canTransfer)
        assertEquals(true, DashboardUiState(accounts = listOf(account(1, AccountStatus.ACTIVE).account)).canTransfer)
        assertEquals("an archived one can't pay", false, DashboardUiState(accounts = listOf(account(3, AccountStatus.ARCHIVED).account)).canTransfer)
    }

    @Test fun archivingAnAccountKeepsTheChoice() = runTest {
        val vm = started()
        vm.setExcludedAccounts(setOf(1))
        accountList.value = listOf(account(1, AccountStatus.ACTIVE), account(2, AccountStatus.ARCHIVED), account(3, AccountStatus.ARCHIVED))
        assertEquals(setOf(2L, 3L), vm.state.value.accountFilterIds)
        assertEquals(setOf(1L), vm.state.value.excludedAccountIds)
        assertEquals(setOf(2L, 3L), recentFilters.last().accountIds)
    }

    /** Hiding a settled debt from the list must not take it out of the numbers. */
    @Test fun aSettledDebtStaysInTheFilterAndTheLayoutArrives() = runTest {
        val balances = (1L..3L).associateWith { Balance.Value(Money(0, usd)) }
        layout.value = AccountLayout(listOf(AccountGroup.DEBTS, AccountGroup.ACCOUNTS), settledIds = setOf(2), balances = balances)
        val vm = started()
        assertEquals(layout.value, vm.state.value.accountLayout)
        assertEquals("an archived account can be left out too", listOf(1L, 2L, 3L), vm.state.value.accounts.map { it.id })
        accountList.value = accountList.value + account(4, AccountStatus.ACTIVE)
        vm.setExcludedAccounts(setOf(1))
        assertEquals(setOf(2L, 3L, 4L), recentFilters.last().accountIds)
    }

    @Test fun aNewActiveAccountIsIncluded() = runTest {
        val vm = started()
        vm.setExcludedAccounts(setOf(1))
        accountList.value = accountList.value + account(4, AccountStatus.ACTIVE)
        assertEquals(setOf(2L, 3L, 4L), vm.state.value.accountFilterIds)
        assertEquals(setOf(2L, 3L, 4L), recentFilters.last().accountIds)
    }
}
