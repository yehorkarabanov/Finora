package com.yehor.finora.ui.recurring

import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.RecurringRepository
import com.yehor.finora.data.repo.ScheduleBlockedException
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.recurring.GenerationIssue
import com.yehor.finora.domain.settings.ResolvedDisplayCurrency
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.AccountPickerSource
import com.yehor.finora.ui.navigation.RecurringEdit
import io.mockk.coEvery
import io.mockk.coVerify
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecurringEditDeleteTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val repository = mockk<RecurringRepository> {
        every { observeSchedule(any()) } returns flowOf(null)
        coEvery { generatedCount(5) } returns 3
        coEvery { delete(5) } returns Unit
    }

    private fun viewModel(): RecurringEditViewModel {
        val transactions = mockk<TransactionRepository> { coEvery { recentCategoryIds(any()) } returns emptyList() }
        val accounts = mockk<AccountRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val categories = mockk<CategoryRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val tags = mockk<TagRepository> { every { observeAllWithUsage() } returns flowOf(emptyList()) }
        val settings = mockk<SettingsRepository> {
            every { displayCurrency } returns flowOf(ResolvedDisplayCurrency(CurrencyRegistry.get("USD"), true))
        }
        val picker = mockk<AccountPickerSource> { every { observe() } returns flowOf(AccountPickerData()) }
        return RecurringEditViewModel(RecurringEdit(5), repository, transactions, accounts, categories, tags, settings, picker)
    }

    @Test
    fun requestLoadsTheGeneratedCountAndDismissClearsIt() = runTest {
        val vm = viewModel()
        vm.state.onEach { }.launchIn(backgroundScope)

        vm.onDeleteRequest()
        assertEquals(3, vm.state.first { it.deleteCount != null }.deleteCount)

        vm.onDismissDelete()
        assertNull(vm.state.value.deleteCount)
        coVerify(exactly = 0) { repository.delete(any()) }
    }

    @Test
    fun confirmDeletesAndMarksSaved() = runTest {
        val vm = viewModel()
        vm.state.onEach { }.launchIn(backgroundScope)

        vm.onDeleteRequest()
        vm.onConfirmDelete()

        assertTrue(vm.state.first { it.saved }.deleted)
        assertNull(vm.state.value.deleteCount)
        coVerify(exactly = 1) { repository.delete(5) }
    }

    @Test
    fun failedDeleteKeepsTheFormOpenAndShowsTheError() = runTest {
        coEvery { repository.delete(5) } throws ScheduleBlockedException(GenerationIssue.ACCOUNT_ARCHIVED)
        val vm = viewModel()
        vm.state.onEach { }.launchIn(backgroundScope)

        vm.onConfirmDelete()

        assertTrue(vm.state.first { it.showArchivedError }.showArchivedError)
        assertFalse(vm.state.value.saved)
    }
}
