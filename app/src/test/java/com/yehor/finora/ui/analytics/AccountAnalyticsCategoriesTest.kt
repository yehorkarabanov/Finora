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
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.NativeRow
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.money.MoneyOverflowException
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.settings.ResolvedDisplayCurrency
import com.yehor.finora.ui.navigation.AccountAnalytics
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.TestScope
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
import com.yehor.finora.domain.account.AccountLayout

@OptIn(ExperimentalCoroutinesApi::class)
class AccountAnalyticsCategoriesTest {
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 11, 20)
    private val usd = CurrencyRegistry.get("USD")
    private val account = Account(7, "a7", usd, AccountType.CASH, null, null, null, AccountStatus.ACTIVE, 0)

    private val food = Category(1, "Food", null, null, CategoryType.EXPENSE, null, 0)
    private val groceries = Category(2, "Groceries", null, null, CategoryType.EXPENSE, 1, 0)
    private val salary = Category(3, "Salary", null, null, CategoryType.INCOME, null, 0)

    private val categories = MutableStateFlow(listOf(food, groceries, salary))
    private val filters = mutableListOf<Pair<TransactionFilter, Measure>>()
    private var expenseRows: () -> List<NativeRow> = { listOf(NativeRow(2, Money(742_10, usd), 11)) }

    private val transactions = mockk<TransactionRepository> {
        every { observeRecent(any(), any()) } returns flowOf(emptyList())
        every { observeAccountFirstDate(7) } returns flowOf(null)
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
        val categoryRepo = mockk<CategoryRepository> { every { observeAll() } returns categories }
        val tags = mockk<TagRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val rates = mockk<RateRepository> { every { observeTable() } returns flowOf(RateTable.EMPTY) }
        val settings = mockk<SettingsRepository> {
            every { displayCurrency } returns flowOf(ResolvedDisplayCurrency(usd, true))
        }
        val analytics = mockk<AnalyticsRepository> {
            every { observeAccountFigures(7, any()) } returns flowOf(null)
            every { observeBalanceSeries(7L, any<List<com.yehor.finora.domain.analytics.Bucket>>()) } returns flowOf(emptyList())
            every { observeByCategory(any(), any()) } answers {
                val f = firstArg<TransactionFilter>()
                val measure = secondArg<Measure>()
                filters += f to measure
                // Re-read the rows on each collection, and re-run when the categories change.
                categories.map {
                    when (measure) {
                        Measure.EXPENSE -> expenseRows()
                        Measure.INCOME -> listOf(NativeRow(3, Money(3000_00, usd), 1))
                        Measure.TRANSFER -> emptyList()
                    }
                }
            }
        }
        val environment = AnalyticsEnvironment(clock, accounts, categoryRepo, tags, rates, settings)
        return AccountAnalyticsViewModel(AccountAnalytics(accountId = 7), SavedStateHandle(), environment, analytics, accounts, transactions)
    }

    private suspend fun TestScope.loaded(vm: AccountAnalyticsViewModel): AccountAnalyticsUiState.Loaded {
        vm.state.onEach { }.launchIn(backgroundScope)
        return vm.state.first { it is AccountAnalyticsUiState.Loaded } as AccountAnalyticsUiState.Loaded
    }

    private fun AccountAnalyticsViewModel.current() = state.value as AccountAnalyticsUiState.Loaded

    @Test
    fun topLevelReports() = runTest {
        val l = loaded(newViewModel())
        assertEquals(1L, l.expense.lines.single().row.categoryId)
        assertEquals(3000_00L, l.income.total.estimate?.amountMinor)
        assertNull(l.sheet)
    }

    @Test
    fun filterIsAccountAndPeriod() = runTest {
        val l = loaded(newViewModel())
        val (f, _) = filters.first()
        assertEquals(setOf(7L), f.accountIds)
        assertEquals(l.env.period.from, f.from)
        assertEquals(l.env.period.toExclusive, f.toExclusive)
    }

    @Test
    fun openEnterBackClose() = runTest {
        val vm = newViewModel()
        loaded(vm)
        vm.openCategories(Measure.EXPENSE)
        assertEquals(Measure.EXPENSE, vm.current().sheet?.measure)
        assertTrue(vm.current().sheet!!.report.breadcrumb.isEmpty())
        vm.enterCategory(1)
        assertEquals(listOf(1L), vm.current().sheet!!.report.breadcrumb.map { it.id })
        vm.backCategories(0)
        assertTrue(vm.current().sheet!!.report.breadcrumb.isEmpty())
        vm.enterCategory(1)
        vm.closeCategories()
        assertNull(vm.current().sheet)
        vm.openCategories(Measure.EXPENSE)
        assertTrue(vm.current().sheet!!.report.breadcrumb.isEmpty())
    }

    @Test
    fun periodChangeKeepsPath() = runTest {
        val vm = newViewModel()
        loaded(vm)
        vm.openCategories(Measure.EXPENSE)
        vm.enterCategory(1)
        vm.selectPeriod(PeriodKind.YEAR)
        assertEquals(listOf(1L), vm.current().sheet!!.report.breadcrumb.map { it.id })
    }

    @Test
    fun periodWithNothingKeepsSheetOpen() = runTest {
        val vm = newViewModel()
        loaded(vm)
        vm.openCategories(Measure.EXPENSE)
        expenseRows = { emptyList() }
        vm.selectPeriod(PeriodKind.YEAR)
        val sheet = vm.current().sheet
        assertNotNull(sheet)
        assertTrue(sheet!!.report.lines.isEmpty())
    }

    @Test
    fun deletedCategoryFallsBackToTop() = runTest {
        val vm = newViewModel()
        loaded(vm)
        vm.openCategories(Measure.EXPENSE)
        vm.enterCategory(1)
        categories.value = listOf(salary)
        assertTrue(vm.current().sheet!!.report.breadcrumb.isEmpty())
    }

    @Test
    fun overflowDoesNotThrow() = runTest {
        expenseRows = { throw MoneyOverflowException("test") }
        val l = loaded(newViewModel())
        assertTrue(l.expense.total.overflowed)
    }
}
