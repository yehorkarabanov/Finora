package com.yehor.finora.ui.operations

import androidx.compose.foundation.ScrollState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.RecurringRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.data.repo.TransferRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransferItem
import com.yehor.finora.domain.settings.ResolvedDisplayCurrency
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.AccountPickerSource
import com.yehor.finora.ui.events.noEvents
import com.yehor.finora.ui.navigation.EditorArgs
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.plus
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Drives the real tab switch: [EditorController.changeMode] with real view models over mocked repositories. */
@OptIn(ExperimentalCoroutinesApi::class)
class EditorTabSwitchTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val usd = CurrencyRegistry.get("USD")
    private val account = Account(1, "Main", usd, AccountType.BANK, null, null, null, AccountStatus.ACTIVE, 0)
    private val other = account.copy(id = 2, name = "Other")

    private class Editor(
        val controller: EditorController,
        val vm: TransactionEditViewModel,
        val transferVm: TransferEditViewModel,
    )

    private class Live<T>(private val read: () -> T) : State<T> {
        override val value: T get() = read()
    }

    private fun editor(scope: CoroutineScope, duplicateOfTransfer: Long? = null): Editor {
        val accounts = mockk<AccountRepository> {
            every { observeAll() } returns flowOf(emptyList())
            coEvery { getAccounts() } returns listOf(account, other)
        }
        val categories = mockk<CategoryRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val tags = mockk<TagRepository> {
            every { observeAllWithUsage() } returns flowOf(emptyList())
            every { observeUsage() } returns flowOf(emptyList())
        }
        val settings = mockk<SettingsRepository> {
            every { displayCurrency } returns flowOf(ResolvedDisplayCurrency(usd, true))
        }
        val transactions = mockk<TransactionRepository> {
            coEvery { recentCategoryIds(any()) } returns emptyList()
            coEvery { defaultAccountId() } returns 1L
        }
        val transfers = mockk<TransferRepository> {
            coEvery { recentCategoryIds(any()) } returns emptyList()
            every { observeTransfer(any()) } returns flowOf(
                TransferItem(
                    id = 9, occurredAt = 0, description = null, category = null, categoryPath = emptyList(),
                    tags = emptyList(), sourceAccount = account, destAccount = other,
                    sentMoney = Money(1200, usd), receivedMoney = Money(1200, usd), createdAt = 0, updatedAt = 0,
                ),
            )
        }
        val recurring = mockk<RecurringRepository>()
        val picker = mockk<AccountPickerSource> { every { observe() } returns flowOf(AccountPickerData()) }
        val expenseArgs = EditorArgs(EditorMode.EXPENSE, null, null, null)
        val transferArgs = EditorArgs(EditorMode.TRANSFER, null, duplicateOfTransfer, null)
        val rates = mockk<com.yehor.finora.data.repo.RateRepository> { every { observeTable() } returns flowOf(com.yehor.finora.domain.rate.RateTable.EMPTY) }
        val vm = TransactionEditViewModel(expenseArgs, transactions, accounts, recurring, categories, tags, settings, picker, rates, noEvents())
        val transferVm = TransferEditViewModel(
            if (duplicateOfTransfer != null) transferArgs else expenseArgs,
            transfers, accounts, categories, tags, settings, picker, noEvents(),
        )
        vm.state.onEach { }.launchIn(scope + Dispatchers.Unconfined)
        transferVm.state.onEach { }.launchIn(scope + Dispatchers.Unconfined)
        val controller = EditorController(
            isEdit = false,
            viewModel = vm,
            transferViewModel = transferVm,
            stateHolder = Live { vm.state.value },
            transferStateHolder = Live { transferVm.state.value },
            transferSelectedHolder = mutableStateOf(duplicateOfTransfer != null),
            stageHolder = mutableStateOf(EditorStage.AMOUNT),
            transferTargetHolder = mutableStateOf(TransferTarget.SENT),
            addAnotherHolder = mutableStateOf(false),
            shelfScroll = ScrollState(0),
            snackbarHostState = SnackbarHostState(),
        )
        return Editor(controller, vm, transferVm)
    }

    @Test fun untouchedNewFormHasNoChangesAndTransferTapKeepsItThatWay() = runTest {
        val e = editor(backgroundScope)
        assertEquals(1L, e.controller.state.selectedAccountId)
        assertFalse(e.controller.hasUnsavedChanges)

        e.controller.changeMode(EditorMode.TRANSFER)

        assertEquals(1L, e.controller.transferState.sourceAccountId)
        assertFalse(e.controller.hasUnsavedChanges)
        e.controller.changeMode(EditorMode.INCOME)
        assertFalse(e.controller.hasUnsavedChanges)
    }

    @Test fun typedAmountCarriedToTransferStaysAChange() = runTest {
        val e = editor(backgroundScope)
        e.vm.onAmountChange("12")
        e.controller.changeMode(EditorMode.TRANSFER)
        assertEquals("12", e.controller.transferState.sentText)
        assertTrue(e.controller.hasUnsavedChanges)
    }

    @Test fun picksOnTransferSurviveAVisitToExpense() = runTest {
        val e = editor(backgroundScope)
        e.controller.changeMode(EditorMode.TRANSFER)
        e.transferVm.onDestChange(2)
        e.transferVm.onToggleTag(3)
        assertTrue(e.controller.hasUnsavedChanges)

        e.controller.changeMode(EditorMode.EXPENSE)
        e.controller.changeMode(EditorMode.TRANSFER)

        assertTrue(e.controller.hasUnsavedChanges)
    }

    @Test fun amountDeletedOnExpenseStillCountsOnTransfer() = runTest {
        val e = editor(backgroundScope)
        e.controller.changeMode(EditorMode.TRANSFER)
        e.transferVm.onSentChange("12")
        e.controller.changeMode(EditorMode.EXPENSE)
        assertEquals("12", e.controller.state.amountText)
        e.vm.onAmountChange("")

        e.controller.changeMode(EditorMode.TRANSFER)

        assertEquals("12", e.controller.transferState.sentText)
        assertTrue(e.controller.hasUnsavedChanges)
    }

    @Test fun untouchedDuplicateTransferHasNoChangesAfterSwitchingAround() = runTest {
        val e = editor(backgroundScope, duplicateOfTransfer = 9)
        assertEquals("12.00", e.controller.transferState.sentText)
        assertFalse(e.controller.hasUnsavedChanges)

        e.controller.changeMode(EditorMode.EXPENSE)
        assertEquals("12.00", e.controller.state.amountText)
        e.controller.changeMode(EditorMode.TRANSFER)

        assertFalse(e.controller.hasUnsavedChanges)
    }

    @Test fun transferPrefillResyncsReceivedWithoutAPhantomChange() = runTest {
        val e = editor(backgroundScope)
        e.transferVm.prefill("7", 1, null, null, "", rebase = true)
        assertEquals("7", e.transferVm.state.value.receivedText)
        assertFalse(e.transferVm.state.value.hasUnsavedChanges)
        e.transferVm.onSentChange("5")
        assertTrue(e.transferVm.state.value.hasUnsavedChanges)
    }

    @Test fun openCalculatorCarriesItsAmountIntoAFilledTransfer() = runTest {
        val e = editor(backgroundScope)
        e.vm.onAmountChange("40")
        e.controller.changeMode(EditorMode.TRANSFER)
        e.controller.changeMode(EditorMode.EXPENSE)
        e.vm.onAmountChange("45") // the calculator wrote 40+5 live

        e.controller.changeMode(EditorMode.TRANSFER, carryAmount = true)

        assertEquals("45", e.controller.transferState.sentText)
    }

    @Test fun openCalculatorCarriesItsAmountIntoAFilledExpense() = runTest {
        val e = editor(backgroundScope)
        e.controller.changeMode(EditorMode.TRANSFER)
        e.transferVm.onSentChange("40")
        e.controller.changeMode(EditorMode.INCOME)
        e.controller.changeMode(EditorMode.TRANSFER)
        e.transferVm.onSentChange("45")

        e.controller.changeMode(EditorMode.INCOME, carryAmount = true)

        assertEquals("45", e.controller.state.amountText)
    }

    @Test fun closedCalculatorKeepsTheFilledAmount() = runTest {
        val e = editor(backgroundScope)
        e.vm.onAmountChange("40")
        e.controller.changeMode(EditorMode.TRANSFER)
        e.controller.changeMode(EditorMode.EXPENSE)
        e.vm.onAmountChange("45")

        e.controller.changeMode(EditorMode.TRANSFER)

        assertEquals("40", e.controller.transferState.sentText)
    }
}
