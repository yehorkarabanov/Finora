package com.yehor.finora.ui.accounts

import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.AnalyticsRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountGroup
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountType.BANK
import com.yehor.finora.domain.account.AccountType.CASH
import com.yehor.finora.domain.account.AccountType.DEBT
import com.yehor.finora.domain.account.AccountType.INVESTMENT
import com.yehor.finora.domain.account.AccountType.OTHER
import com.yehor.finora.domain.account.AccountType.SAVINGS
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.account.TotalTypes
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.settings.ResolvedDisplayCurrency
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TotalViewModelTest {
    private val pln = CurrencyRegistry.get("PLN")
    private val saved = MutableStateFlow(TotalTypes.DEFAULT)
    private val settings = mockk<SettingsRepository> {
        every { displayCurrency } returns flowOf(ResolvedDisplayCurrency(pln, true))
        every { totalTypes } returns saved
        coEvery { setTotalTypes(any()) } answers { saved.value = firstArg() }
    }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun account(id: Long, type: AccountType, minor: Long) =
        AccountWithBalance(Account(id, "a$id", pln, type, null, null, null, AccountStatus.ACTIVE, 0), Balance.Value(Money(minor, pln)), true)

    private fun TestScope.newViewModel(): AccountsViewModel {
        val repository = mockk<AccountRepository> {
            every { observeAll() } returns flowOf(listOf(account(1, BANK, 3_000), account(2, INVESTMENT, 500), account(3, DEBT, 70)))
            every { observeGroupOrder() } returns flowOf(AccountGroup.entries)
        }
        val rates = mockk<RateRepository> { every { observeTable() } returns flowOf(RateTable.EMPTY) }
        val analytics = mockk<AnalyticsRepository> { every { observeBalanceSeries(any<List<Long>>(), any()) } returns flowOf(emptyMap()) }
        return AccountsViewModel(repository, rates, settings, analytics).also {
            it.state.onEach { }.launchIn(backgroundScope)
            runCurrent()
        }
    }

    private val AccountsViewModel.card get() = state.value.valuation!!
    private val AccountsViewModel.total get() = card.total!!.amountMinor

    @Test fun showNowChangesTheTotalWithoutSaving() = runTest {
        val vm = newViewModel()
        assertEquals(3_000L, vm.total)
        assertFalse(vm.card.temporary)
        vm.showTotal(setOf(BANK, INVESTMENT))
        assertEquals(3_500L, vm.total)
        assertTrue(vm.card.temporary)
        assertEquals("the split bar covers what is counted", listOf(1L, 2L), vm.state.value.shares.map { it.first })
        coVerify(exactly = 0) { settings.setTotalTypes(any()) }
        vm.restoreTotal()
        assertEquals(3_000L, vm.total)
        assertFalse(vm.card.temporary)
    }

    @Test fun showNowWithTheDefaultChoiceIsNotTemporary() = runTest {
        val vm = newViewModel()
        vm.showTotal(setOf(BANK, INVESTMENT))
        vm.showTotal(setOf(BANK))
        assertEquals(3_000L, vm.total)
        assertFalse(vm.card.temporary)
    }

    @Test fun showNowLastsUntilAnotherTabWasOpened() = runTest {
        val vm = newViewModel()
        vm.onTabVisit(4)
        vm.showTotal(setOf(DEBT))
        vm.onTabVisit(4) // back from an account's page, or a rotation
        assertEquals(70L, vm.total)
        vm.onTabVisit(6)
        assertEquals(3_000L, vm.total)
        assertFalse(vm.card.temporary)
    }

    @Test fun noTotalIsShownBeforeTheSavedChoiceIsRead() = runTest {
        val late = MutableSharedFlow<Set<AccountType>>()
        every { settings.totalTypes } returns late
        val vm = newViewModel()
        assertTrue("a total of the default types would jump", vm.state.value.loading)
        late.emit(setOf(INVESTMENT))
        assertEquals(500L, vm.total)
    }

    @Test fun byDefaultIsSavedAndStays() = runTest {
        val vm = newViewModel()
        vm.onTabVisit(1)
        vm.saveTotalTypes(setOf(BANK, DEBT))
        assertEquals(3_070L, vm.total)
        assertFalse(vm.card.temporary)
        vm.onTabVisit(3)
        assertEquals(3_070L, vm.total)
    }

    @Test fun typesWithoutAnAccountKeepTheirSavedState() = runTest {
        val vm = newViewModel()
        vm.saveTotalTypes(setOf(DEBT))
        assertEquals("cash, savings and other were not on the list", setOf(DEBT, CASH, SAVINGS, OTHER), saved.value)
    }
}
