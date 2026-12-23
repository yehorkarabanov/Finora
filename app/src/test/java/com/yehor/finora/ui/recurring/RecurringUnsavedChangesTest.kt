package com.yehor.finora.ui.recurring

import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.RecurringRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.settings.ResolvedDisplayCurrency
import com.yehor.finora.ui.navigation.RecurringNew
import io.mockk.coEvery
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
import org.junit.Before
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.AccountPickerSource

class RecurringUnsavedChangesTest {
    private val form = RecurringFormState(name = "Rent", amountText = "500", accountId = 1)
    private val b = form.savedFields()

    @Test fun noBaselineMeansNoChanges() = assertFalse(RecurringFormLogic.hasUnsavedChanges(form.copy(name = "X"), null))
    @Test fun untouchedHasNoChanges() = assertFalse(RecurringFormLogic.hasUnsavedChanges(form, b))
    @Test fun frequencyIsAChange() =
        assertTrue(RecurringFormLogic.hasUnsavedChanges(form.copy(frequency = form.frequency.select(FrequencyPreset.WEEKLY)), b))
    @Test fun endDateIsAChange() = assertTrue(RecurringFormLogic.hasUnsavedChanges(form.copy(endDate = LocalDate.of(2027, 1, 1)), b))
    @Test fun tagIsAChange() = assertTrue(RecurringFormLogic.hasUnsavedChanges(form.copy(selectedTagIds = setOf(3L)), b))
    @Test fun changedBackIsNoChange() = assertFalse(RecurringFormLogic.hasUnsavedChanges(form.copy(name = "X").copy(name = "Rent"), b))
    @Test fun kindAndArchivedFlagAreNoChange() =
        assertFalse(RecurringFormLogic.hasUnsavedChanges(form.copy(kind = TransactionKind.INCOME, accountArchived = true), b))
}

@OptIn(ExperimentalCoroutinesApi::class)
class RecurringEditBaselineTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(): RecurringEditViewModel {
        val repository = mockk<RecurringRepository>()
        val transactions = mockk<TransactionRepository> {
            coEvery { recentCategoryIds(any()) } returns emptyList()
            coEvery { defaultAccountId() } returns null
        }
        val accounts = mockk<AccountRepository> {
            every { observeAll() } returns flowOf(emptyList())
            coEvery { getAccounts() } returns emptyList()
        }
        val categories = mockk<CategoryRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val tags = mockk<TagRepository> { every { observeAllWithUsage() } returns flowOf(emptyList()) }
        val settings = mockk<SettingsRepository> {
            every { displayCurrency } returns flowOf(ResolvedDisplayCurrency(CurrencyRegistry.get("USD"), true))
        }
        val picker = mockk<AccountPickerSource> { every { observe() } returns flowOf(AccountPickerData()) }
        return RecurringEditViewModel(RecurringNew, repository, transactions, accounts, categories, tags, settings, picker)
    }

    @Test
    fun untouchedNewFormHasNoChangesAndEditingFlipsIt() = runTest {
        val vm = viewModel()
        vm.state.onEach { }.launchIn(backgroundScope)
        assertFalse(vm.state.first { !it.loading }.hasUnsavedChanges)

        vm.onNameChange("Rent")
        assertTrue(vm.state.value.hasUnsavedChanges)

        vm.onNameChange("")
        assertFalse(vm.state.value.hasUnsavedChanges)
    }
}
