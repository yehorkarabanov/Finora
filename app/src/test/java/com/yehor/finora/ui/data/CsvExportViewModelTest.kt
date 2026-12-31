package com.yehor.finora.ui.data

import android.net.Uri
import com.yehor.finora.data.dataio.CsvExportResult
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.BackupRepository
import com.yehor.finora.data.repo.CategoryRepository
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
import com.yehor.finora.domain.operation.ExportLine
import com.yehor.finora.domain.operation.ExportSummary
import com.yehor.finora.domain.operation.FilterCodec
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.ui.navigation.DataCsv
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.every
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class CsvExportViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val transactions = mockk<TransactionRepository>()
    private val backup = mockk<BackupRepository>()

    private fun newViewModel(
        filter: TransactionFilter = TransactionFilter(),
        accountList: Flow<List<AccountWithBalance>> = flowOf(emptyList()),
        layout: AccountLayout = AccountLayout(),
    ): CsvExportViewModel {
        every { transactions.observeFirstDate() } returns flowOf(LocalDate.of(2020, 1, 15))
        val accounts = mockk<AccountRepository> {
            every { observeAll() } returns accountList
            every { observeLayout() } returns flowOf(layout)
        }
        val categories = mockk<CategoryRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val tags = mockk<TagRepository> { every { observeAllWithUsage() } returns flowOf(emptyList()) }
        val route = DataCsv(filter = FilterCodec.encode(filter))
        return CsvExportViewModel(route, transactions, backup, accounts, categories, tags)
    }

    private fun account(id: Long): AccountWithBalance {
        val uah = CurrencyRegistry.get("UAH")
        return AccountWithBalance(
            Account(id, "A$id", uah, AccountType.BANK, null, null, null, AccountStatus.ACTIVE, 0L),
            Balance.Value(Money(0L, uah)),
        )
    }

    @Test fun deletedAccountIdIsPrunedToAllAccountsAndSummaryRecalculated() {
        coEvery { transactions.exportSummary(any()) } returns ExportSummary(7, 1L, 2L, listOf("UAH"))
        coEvery { transactions.exportSummary(match { it.accountIds.isNotEmpty() }) } returns ExportSummary.EMPTY
        val vm = newViewModel(
            filter = TransactionFilter(accountIds = setOf(99L)),
            accountList = flowOf(listOf(account(1L))),
        )
        assertTrue(vm.state.value.listsLoaded)
        assertEquals(TransactionFilter(), vm.state.value.filter)
        assertEquals(7, vm.state.value.summary.count)
    }

    @Test fun filterIsKeptAndNotLoadedUntilListsEmit() {
        coEvery { transactions.exportSummary(any()) } returns ExportSummary.EMPTY
        val accountList = MutableSharedFlow<List<AccountWithBalance>>(extraBufferCapacity = 1)
        val limited = TransactionFilter(accountIds = setOf(1L))
        val vm = newViewModel(filter = limited, accountList = accountList)
        // Before load: the screen reads listsLoaded = false and shows "Loading…" instead of "All accounts".
        assertFalse(vm.state.value.listsLoaded)
        assertEquals(limited, vm.state.value.filter)
        accountList.tryEmit(listOf(account(1L)))
        assertTrue(vm.state.value.listsLoaded)
        assertEquals(limited, vm.state.value.filter)
    }

    @Test fun aSettledDebtIsStillListedForTheFilter() {
        coEvery { transactions.exportSummary(any()) } returns ExportSummary.EMPTY
        val layout = AccountLayout(listOf(AccountGroup.DEBTS, AccountGroup.ACCOUNTS), settledIds = setOf(2))
        val vm = newViewModel(accountList = flowOf(listOf(account(1L), account(2L))), layout = layout)
        assertEquals(layout, vm.state.value.accountLayout)
        assertEquals(listOf(1L, 2L), vm.state.value.accounts.map { it.id })
    }

    @Test fun stateCarriesFirstDate() = runTest {
        coEvery { transactions.exportSummary(any()) } returns ExportSummary.EMPTY
        val vm = newViewModel()
        assertEquals(LocalDate.of(2020, 1, 15), vm.state.first { it.firstDate != null }.firstDate)
    }

    @Test fun summaryFollowsFilter() {
        coEvery { transactions.exportSummary(any()) } returns ExportSummary.EMPTY
        coEvery { transactions.exportSummary(match { it.types.isNotEmpty() }) } returns
            ExportSummary(412, 1L, 2L, listOf("UAH"))
        val vm = newViewModel()
        assertEquals(0, vm.state.value.summary.count)
        vm.onFilterChange(TransactionFilter(types = setOf(OperationType.EXPENSE)))
        assertEquals(412, vm.state.value.summary.count)
    }

    @Test fun slowEarlierSummaryDoesNotOverwriteLaterOne() {
        val a = TransactionFilter(types = setOf(OperationType.EXPENSE))
        val b = TransactionFilter(types = setOf(OperationType.INCOME))
        val gateA = CompletableDeferred<ExportSummary>()
        val gateB = CompletableDeferred<ExportSummary>()
        coEvery { transactions.exportSummary(any()) } returns ExportSummary.EMPTY
        coEvery { transactions.exportSummary(a) } coAnswers { gateA.await() }
        coEvery { transactions.exportSummary(b) } coAnswers { gateB.await() }
        val vm = newViewModel()
        vm.onFilterChange(a)
        vm.onFilterChange(b)
        gateB.complete(ExportSummary(2, 1L, 2L, listOf("USD")))
        gateA.complete(ExportSummary(1, 1L, 2L, listOf("UAH")))
        assertEquals(b, vm.state.value.filter)
        assertEquals(2, vm.state.value.summary.count)
    }

    private fun counted(count: Int, category: String) = ExportSummary(
        count, 1L, 2L, listOf("UAH"), listOf(ExportLine(OperationType.EXPENSE, 1L, category, Money(-100L, CurrencyRegistry.get("UAH")))),
    )

    @Test fun theOldFileStaysUntilTheNewOneIsCounted() {
        val a = TransactionFilter(types = setOf(OperationType.EXPENSE))
        val gate = CompletableDeferred<ExportSummary>()
        coEvery { transactions.exportSummary(any()) } returns counted(7, "Food")
        coEvery { transactions.exportSummary(a) } coAnswers { gate.await() }
        val vm = newViewModel()
        vm.onFilterChange(a)
        assertEquals(counted(7, "Food"), vm.state.value.summary)
        gate.complete(counted(2, "Fuel"))
        assertEquals(counted(2, "Fuel"), vm.state.value.summary)
    }

    @Test fun linesOfEarlierConditionsNeverComeBack() {
        val a = TransactionFilter(types = setOf(OperationType.EXPENSE))
        val b = TransactionFilter(types = setOf(OperationType.INCOME))
        val gates = listOf(a, b).associateWith { CompletableDeferred<ExportSummary>() }
        coEvery { transactions.exportSummary(any()) } returns counted(7, "Food")
        // A query that does not notice that it was cancelled.
        gates.forEach { (filter, gate) -> coEvery { transactions.exportSummary(filter) } coAnswers { withContext(NonCancellable) { gate.await() } } }
        val vm = newViewModel()
        vm.onFilterChange(a)
        vm.onFilterChange(b)
        gates.getValue(b).complete(counted(2, "Salary"))
        gates.getValue(a).complete(counted(5, "Fuel"))
        assertEquals(counted(2, "Salary"), vm.state.value.summary)
    }

    @Test fun nothingIsCountedBeforeTheFirstSummary() {
        val gate = CompletableDeferred<ExportSummary>()
        coEvery { transactions.exportSummary(any()) } coAnswers { gate.await() }
        val vm = newViewModel()
        assertFalse(vm.state.value.isCounted)
        gate.complete(ExportSummary.EMPTY)
        assertTrue(vm.state.value.isCounted)
    }

    @Test fun summaryFailureIsEmpty() {
        coEvery { transactions.exportSummary(any()) } throws IllegalStateException("boom")
        val vm = newViewModel()
        assertEquals(ExportSummary.EMPTY, vm.state.value.summary)
        assertTrue(vm.state.value.isCounted)
    }

    @Test fun filterChangeIgnoredWhileBusy() {
        coEvery { transactions.exportSummary(any()) } returns ExportSummary.EMPTY
        val gate = CompletableDeferred<Result<CsvExportResult>>()
        coEvery { backup.exportCsv(any(), any(), any(), any()) } coAnswers { gate.await() }
        val vm = newViewModel()
        vm.exportCsv(mockk<Uri>(), "x.csv")
        assertEquals(true, vm.state.value.isBusy)
        vm.onFilterChange(TransactionFilter(types = setOf(OperationType.INCOME)))
        assertEquals(TransactionFilter(), vm.state.value.filter)
        gate.complete(Result.success(CsvExportResult("x.csv", 0)))
    }
}
