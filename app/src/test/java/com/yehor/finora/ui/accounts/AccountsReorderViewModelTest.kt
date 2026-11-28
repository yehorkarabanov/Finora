package com.yehor.finora.ui.accounts

import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.AnalyticsRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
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

    private fun account(id: Long, status: AccountStatus = AccountStatus.ACTIVE) = AccountWithBalance(
        Account(id, "a$id", usd, AccountType.CASH, null, null, null, status, 0),
        Balance.Value(Money(0, usd)),
    )

    private val repository = mockk<AccountRepository>()

    private val source = MutableStateFlow(emptyList<AccountWithBalance>())

    private fun TestScope.newViewModel(accounts: List<AccountWithBalance>): AccountsViewModel {
        source.value = accounts
        every { repository.observeAll() } returns source
        every { repository.saveOrder(any()) } returns Job()
        val rates = mockk<RateRepository> { every { observeTable() } returns flowOf(RateTable.EMPTY) }
        val settings = mockk<SettingsRepository> {
            every { displayCurrency } returns flowOf(ResolvedDisplayCurrency(usd, true))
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
        vm.moveAccount(0, 2)
        assertTrue(vm.state.value.reordering)
        assertEquals(listOf(2L, 3L, 1L), vm.state.value.active.map { it.account.id })
        assertEquals(listOf(9L), vm.state.value.archived.map { it.account.id })
    }

    @Test fun finishWritesOnceAndOnlyWhenChanged() = runTest {
        val vm = newViewModel(three)
        vm.startReorder()
        vm.moveAccount(0, 2)
        vm.finishReorder()
        vm.finishReorder()
        verify(exactly = 1) { repository.saveOrder(listOf(2L, 3L, 1L)) }
        assertFalse(vm.state.value.reordering)
    }

    @Test fun finishWithoutMoveDoesNotWrite() = runTest {
        val vm = newViewModel(three)
        vm.startReorder()
        vm.finishReorder()
        verify(exactly = 0) { repository.saveOrder(any()) }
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
        vm.moveAccount(0, 1)
        assertEquals(listOf(3L, 2L), vm.state.value.active.map { it.account.id })
        vm.finishReorder()
        verify(exactly = 1) { repository.saveOrder(listOf(3L, 2L)) }
    }

    @Test fun moveAfterAccountAddedMidModeUsesShownOrder() = runTest {
        val vm = newViewModel(listOf(account(1), account(2), account(3)))
        vm.startReorder()
        source.value = listOf(account(1), account(2), account(3), account(4))
        vm.moveAccount(3, 0)
        assertEquals(listOf(4L, 1L, 2L, 3L), vm.state.value.active.map { it.account.id })
    }
}
