package com.yehor.finora.ui.accounts

import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.AnalyticsRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountGroup
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.account.TotalTypes
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.settings.ResolvedDisplayCurrency
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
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
class AccountsReorderViewModelTest {
    private val usd = CurrencyRegistry.get("USD")

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun account(id: Long, status: AccountStatus = AccountStatus.ACTIVE, type: AccountType = AccountType.CASH) =
        AccountWithBalance(Account(id, "a$id", usd, type, null, null, null, status, 0), Balance.Value(Money(0, usd)))

    private fun debt(id: Long, minor: Long = 100, hasEntries: Boolean = true) = AccountWithBalance(
        Account(id, "d$id", usd, AccountType.DEBT, null, null, null, AccountStatus.ACTIVE, 0), Balance.Value(Money(minor, usd)), hasEntries,
    )

    private fun settled(id: Long) = debt(id, minor = 0)

    private val accountsFirst = listOf(AccountGroup.ACCOUNTS, AccountGroup.DEBTS)
    private val debtsFirst = listOf(AccountGroup.DEBTS, AccountGroup.ACCOUNTS)

    private val repository = mockk<AccountRepository>()

    private val source = MutableStateFlow(emptyList<AccountWithBalance>())

    private fun TestScope.newViewModel(accounts: List<AccountWithBalance>): AccountsViewModel {
        source.value = accounts
        every { repository.observeAll() } returns source
        every { repository.observeGroupOrder() } returns flowOf(accountsFirst)
        every { repository.saveOrder(any(), any()) } returns Job()
        val rates = mockk<RateRepository> { every { observeTable() } returns flowOf(RateTable.EMPTY) }
        val settings = mockk<SettingsRepository> {
            every { displayCurrency } returns flowOf(ResolvedDisplayCurrency(usd, true))
            every { totalTypes } returns flowOf(TotalTypes.DEFAULT)
        }
        val analytics = mockk<AnalyticsRepository> {
            every { observeBalanceSeries(any<List<Long>>(), any()) } returns flowOf(emptyMap())
        }
        val vm = AccountsViewModel(repository, rates, settings, analytics)
        vm.state.onEach { }.launchIn(backgroundScope)
        runCurrent()
        return vm
    }

    private val three = listOf(account(1), account(2), account(3), account(9, AccountStatus.ARCHIVED))

    @Test fun startShowsReorderingInDraftOrder() = runTest {
        val vm = newViewModel(three)
        vm.startReorder()
        vm.moveAccount(AccountGroup.ACCOUNTS, 0, 2)
        assertTrue(vm.state.value.reordering)
        assertEquals(listOf(2L, 3L, 1L), vm.state.value.active.map { it.account.id })
        assertEquals(listOf(9L), vm.state.value.archived.map { it.account.id })
    }

    @Test fun finishWritesOnceAndOnlyWhenChanged() = runTest {
        val vm = newViewModel(three)
        vm.startReorder()
        vm.moveAccount(AccountGroup.ACCOUNTS, 0, 2)
        vm.finishReorder()
        vm.finishReorder()
        verify(exactly = 1) { repository.saveOrder(listOf(2L, 3L, 1L), accountsFirst) }
        assertFalse(vm.state.value.reordering)
    }

    @Test fun finishWithoutMoveDoesNotWrite() = runTest {
        val vm = newViewModel(three)
        vm.startReorder()
        vm.finishReorder()
        verify(exactly = 0) { repository.saveOrder(any(), any()) }
        assertFalse(vm.state.value.reordering)
    }

    @Test fun startNeedsTwoActive() = runTest {
        val vm = newViewModel(listOf(account(1), account(9, AccountStatus.ARCHIVED)))
        vm.startReorder()
        assertFalse(vm.state.value.reordering)
    }

    @Test fun moveAfterAccountArchivedMidModeUsesShownOrder() = runTest {
        val vm = newViewModel(listOf(account(1), account(2), account(3)))
        vm.startReorder()
        source.value = listOf(account(1, AccountStatus.ARCHIVED), account(2), account(3))
        vm.moveAccount(AccountGroup.ACCOUNTS, 0, 1)
        assertEquals(listOf(3L, 2L), vm.state.value.active.map { it.account.id })
        vm.finishReorder()
        verify(exactly = 1) { repository.saveOrder(listOf(3L, 2L), accountsFirst) }
    }

    @Test fun moveAfterAccountAddedMidModeUsesShownOrder() = runTest {
        val vm = newViewModel(listOf(account(1), account(2), account(3)))
        vm.startReorder()
        source.value = listOf(account(1), account(2), account(3), account(4))
        vm.moveAccount(AccountGroup.ACCOUNTS, 3, 0)
        assertEquals(listOf(4L, 1L, 2L, 3L), vm.state.value.active.map { it.account.id })
    }

    @Test fun settledDebtsKeepTheirPlaceAmongTheirNeighbors() = runTest {
        val vm = newViewModel(listOf(account(1), debt(2), settled(3), debt(4)))
        assertEquals(setOf(3L), vm.state.value.layout.settledIds)
        vm.startReorder()
        vm.moveAccount(AccountGroup.DEBTS, 1, 0) // 4 above 2; 3 is not shown
        assertEquals(listOf(4L, 2L), vm.state.value.sections.last().open.map { it.account.id })
        vm.finishReorder()
        verify(exactly = 1) { repository.saveOrder(listOf(1L, 4L, 2L, 3L), accountsFirst) }
    }

    @Test fun groupsCanBeSwapped() = runTest {
        val vm = newViewModel(listOf(account(1), debt(2)))
        assertTrue(vm.state.value.canReorder)
        vm.startReorder()
        vm.moveGroup(1, 0)
        assertEquals(debtsFirst, vm.state.value.sections.map { it.group })
        vm.finishReorder()
        verify(exactly = 1) { repository.saveOrder(listOf(1L, 2L), debtsFirst) }
    }

    @Test fun aGroupOfOnlySettledDebtsCanBeMovedToo() = runTest {
        val vm = newViewModel(listOf(account(1), settled(2)))
        vm.startReorder()
        vm.moveGroup(0, 1)
        vm.finishReorder()
        verify(exactly = 1) { repository.saveOrder(listOf(1L, 2L), debtsFirst) }
    }

    @Test fun oneAccountHasNothingToReorder() = runTest {
        val vm = newViewModel(listOf(account(1)))
        assertFalse(vm.state.value.canReorder)
        vm.startReorder()
        assertFalse(vm.state.value.reordering)
    }

    @Test fun debtTotalsArriveInTheState() = runTest {
        val vm = newViewModel(listOf(account(1), debt(2, 15_500), debt(3, -4_000), settled(4)))
        assertEquals(15_500L, vm.state.value.debtTotals!!.owedToMe!!.amountMinor)
        assertEquals(-4_000L, vm.state.value.debtTotals!!.iOwe!!.amountMinor)
    }
}
