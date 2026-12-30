package com.yehor.finora.ui.operations

import app.cash.turbine.test
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.AnalyticsClock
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
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionSort
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.settings.ResolvedDisplayCurrency
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionsResetTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val transactions = mockk<TransactionRepository>(relaxed = true) {
        every { observeSummary(any()) } returns flowOf(emptyList())
        every { observeFirstDate() } returns flowOf(LocalDate.of(2022, 2, 1))
    }

    private fun newViewModel(
        accountList: List<AccountWithBalance> = emptyList(),
        layout: AccountLayout = AccountLayout(),
    ): TransactionsViewModel {
        val accounts = mockk<AccountRepository> {
            every { observeAll() } returns flowOf(accountList)
            every { observeLayout() } returns flowOf(layout)
        }
        val categories = mockk<CategoryRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val tags = mockk<TagRepository> { every { observeAllWithUsage() } returns flowOf(emptyList()) }
        val rates = mockk<RateRepository> { every { observeTable() } returns flowOf(RateTable.EMPTY) }
        val settings = mockk<SettingsRepository> {
            every { displayCurrency } returns flowOf(ResolvedDisplayCurrency(CurrencyRegistry.get("USD"), true))
        }
        val clock = mockk<AnalyticsClock> {
            every { days() } returns flowOf(LocalDate.of(2026, 12, 30))
            every { zone() } returns ZoneOffset.UTC
            every { now() } returns 0
        }
        return TransactionsViewModel(TransactionFilter(), transactions, accounts, categories, tags, rates, settings, clock)
    }

    @Test
    fun stateCarriesFirstDate() = runTest {
        val vm = newViewModel()
        vm.state.launchIn(backgroundScope)
        advanceUntilIdle()
        assertEquals(LocalDate.of(2022, 2, 1), vm.state.value.firstDate)
    }

    @Test
    fun theMonthIsTheCurrentOneFromItsFirstDayToTheNext() = runTest {
        val vm = newViewModel()
        vm.month.launchIn(backgroundScope)
        advanceUntilIdle()
        assertEquals(YearMonth.of(2026, 12), vm.month.value?.month)
        fun start(year: Int, month: Int) = LocalDate.of(year, month, 1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        verify { transactions.observeSummary(TransactionFilter(from = start(2026, 12), toExclusive = start(2027, 1))) }
    }

    @Test
    fun aSettledDebtIsStillListedForTheFilter() = runTest {
        val usd = CurrencyRegistry.get("USD")
        fun account(id: Long, type: AccountType) = AccountWithBalance(
            Account(id, "a$id", usd, type, null, null, null, AccountStatus.ACTIVE, 0), Balance.Value(Money(0, usd)), hasEntries = true,
        )
        val layout = AccountLayout(listOf(AccountGroup.DEBTS, AccountGroup.ACCOUNTS), settledIds = setOf(2))
        val vm = newViewModel(listOf(account(1, AccountType.BANK), account(2, AccountType.DEBT)), layout)
        vm.state.launchIn(backgroundScope)
        advanceUntilIdle()
        assertEquals(layout, vm.state.value.accountLayout)
        assertEquals(listOf(1L, 2L), vm.state.value.accounts.map { it.id })
    }

    @Test
    fun stateCarriesDisplayCurrency() = runTest {
        val vm = newViewModel()
        vm.state.launchIn(backgroundScope)
        advanceUntilIdle()
        assertEquals(CurrencyRegistry.get("USD"), vm.state.value.displayCurrency)
    }

    private val income = TransactionFilter(types = setOf(OperationType.INCOME))

    private fun TransactionsViewModel.change() {
        onFilterChange(income)
        onSortChange(TransactionSort.AMOUNT_ASC)
        onSearchText("rent")
    }

    @Test
    fun resetToDefaultFromChangedStateReturnsSnapshotAndStateEqualsFreshStart() = runTest {
        val vm = newViewModel()
        vm.state.onEach { }.launchIn(backgroundScope)
        vm.change()
        advanceUntilIdle()
        assertEquals(income.copy(text = "rent"), vm.state.value.filter)

        assertNotNull(vm.resetToDefault())
        advanceUntilIdle()

        assertEquals(TransactionFilter(), vm.state.value.filter)
        assertEquals(TransactionSort.DATE_DESC, vm.state.value.sort)
        assertEquals("", vm.searchText.value)
    }

    @Test
    fun restoreReturnsThePreviousState() = runTest {
        val vm = newViewModel()
        vm.state.onEach { }.launchIn(backgroundScope)
        vm.change()
        advanceUntilIdle()
        val snapshot = vm.resetToDefault()!!
        advanceUntilIdle()

        vm.restore(snapshot)
        advanceUntilIdle()

        assertEquals(income.copy(text = "rent"), vm.state.value.filter)
        assertEquals(TransactionSort.AMOUNT_ASC, vm.state.value.sort)
        assertEquals("rent", vm.searchText.value)
    }

    @Test
    fun typedSearchNotYetInTheFilterStillResetsTheTextField() = runTest {
        val vm = newViewModel()
        vm.state.onEach { }.launchIn(backgroundScope)
        vm.onSearchText("re") // the 300 ms debounce has not put it in the filter yet

        assertNotNull(vm.resetToDefault())
        advanceUntilIdle()

        assertEquals("", vm.searchText.value)
        assertEquals("", vm.state.value.filter.text)
    }

    @Test
    fun resetAsksTheListToScrollToTop() = runTest {
        val vm = newViewModel()
        vm.state.onEach { }.launchIn(backgroundScope)
        vm.change()
        advanceUntilIdle()
        vm.scrollToTopRequests.test {
            awaitItem() // the change's own request
            assertNotNull(vm.resetToDefault())
            awaitItem()
        }
    }

    @Test
    fun filterAndSortChangesAskTheListToScrollToTop() = runTest {
        val vm = newViewModel()
        vm.state.onEach { }.launchIn(backgroundScope)
        advanceUntilIdle()
        vm.scrollToTopRequests.test {
            vm.onFilterChange(income)
            awaitItem()
            vm.onSortChange(TransactionSort.AMOUNT_ASC)
            awaitItem()
            vm.clearFilters()
            awaitItem()
        }
    }

    @Test
    fun unchangedFilterOrSortDoesNotAskForAScroll() = runTest {
        val vm = newViewModel()
        vm.state.onEach { }.launchIn(backgroundScope)
        advanceUntilIdle()
        vm.scrollToTopRequests.test {
            vm.onFilterChange(vm.state.value.filter)
            vm.onSortChange(vm.state.value.sort)
            expectNoEvents()
        }
    }

    @Test
    fun noOpResetDoesNotAskForAScroll() = runTest {
        val vm = newViewModel()
        vm.state.onEach { }.launchIn(backgroundScope)
        advanceUntilIdle()
        vm.scrollToTopRequests.test {
            assertNull(vm.resetToDefault())
            expectNoEvents()
        }
    }

    @Test
    fun resetToDefaultFromDefaultReturnsNullAndEmitsNothing() = runTest {
        val vm = newViewModel()
        vm.state.onEach { }.launchIn(backgroundScope)
        advanceUntilIdle()
        vm.state.test {
            awaitItem()
            assertNull(vm.resetToDefault())
            expectNoEvents()
        }
    }
}
