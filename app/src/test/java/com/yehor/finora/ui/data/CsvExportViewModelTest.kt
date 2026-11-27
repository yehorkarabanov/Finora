package com.yehor.finora.ui.data

import android.net.Uri
import com.yehor.finora.data.dataio.CsvExportResult
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.BackupRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.operation.ExportSummary
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.ui.navigation.DataCsv
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.every
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CsvExportViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val transactions = mockk<TransactionRepository>()
    private val backup = mockk<BackupRepository>()

    private fun newViewModel(): CsvExportViewModel {
        val accounts = mockk<AccountRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val categories = mockk<CategoryRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val tags = mockk<TagRepository> { every { observeAllWithUsage() } returns flowOf(emptyList()) }
        return CsvExportViewModel(DataCsv(), transactions, backup, accounts, categories, tags)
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

    @Test fun summaryFailureIsEmpty() {
        coEvery { transactions.exportSummary(any()) } throws IllegalStateException("boom")
        val vm = newViewModel()
        assertEquals(ExportSummary.EMPTY, vm.state.value.summary)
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
