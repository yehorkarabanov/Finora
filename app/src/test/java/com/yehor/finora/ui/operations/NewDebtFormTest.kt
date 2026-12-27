package com.yehor.finora.ui.operations

import androidx.compose.foundation.ScrollState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.OpeningBalanceOrderException
import com.yehor.finora.data.repo.RecurringRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.data.repo.TransferRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.account.isUnsaved
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionDraft
import com.yehor.finora.domain.operation.TransferDraft
import com.yehor.finora.domain.settings.ResolvedDisplayCurrency
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.AccountPickerSource
import com.yehor.finora.ui.events.noEvents
import com.yehor.finora.ui.navigation.EditorArgs
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle

/** A person typed in the editor before they exist: real view models and [EditorController] over a tiny in-memory store. */
@OptIn(ExperimentalCoroutinesApi::class)
class NewDebtFormTest {
    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")

    private val stored = MutableStateFlow(
        listOf(accountOf(1, "Bank", AccountType.BANK), accountOf(2, "Cash", AccountType.CASH)),
    )
    private val transactionsSaved = mutableListOf<TransactionDraft>()
    private val transfersSaved = mutableListOf<TransferDraft>()

    /** Runs inside every save; a test may suspend or fail it. */
    private var onSave: suspend () -> Unit = {}

    /** The query behind the form's recent categories; complete unless a test holds it back. */
    private var recentCategories = CompletableDeferred(Unit)
    private val pickerData = AccountPickerData(AccountLayout(settledIds = setOf(2)))

    private fun accountOf(id: Long, name: String, type: AccountType) =
        AccountWithBalance(Account(id, name, pln, type, null, null, null, AccountStatus.ACTIVE, 0), Balance.Value(Money(0, pln)))

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val accounts = mockk<AccountRepository> {
        every { observeAll() } returns stored
        coEvery { getAccounts() } answers { stored.value.map { it.account } }
        coEvery { withNewDebts<Any?>(any(), any(), any()) } coAnswers {
            val before = stored.value
            val ids = firstArg<List<NewDebt>>().mapIndexed { i, debt -> debt.id to before.maxOf { it.account.id } + 1 + i }.toMap()
            // Written first and undone by a failure, like a transaction.
            stored.value = before + firstArg<List<NewDebt>>().map { accountOf(ids.getValue(it.id), it.name, AccountType.DEBT) }
            try {
                thirdArg<suspend ((Long) -> Long) -> Any?>().invoke { ids[it] ?: it }
            } catch (e: Exception) {
                stored.value = before
                throw e
            }
        }
    }

    private class Editor(val controller: EditorController, val vm: TransactionEditViewModel, val transferVm: TransferEditViewModel)

    private class Live<T>(private val read: () -> T) : State<T> {
        override val value: T get() = read()
    }

    private fun editor(scope: CoroutineScope, mode: EditorMode = EditorMode.EXPENSE): Editor {
        val categories = mockk<CategoryRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val tags = mockk<TagRepository> {
            every { observeAllWithUsage() } returns flowOf(emptyList())
            every { observeUsage() } returns flowOf(emptyList())
        }
        val settings = mockk<SettingsRepository> { every { displayCurrency } returns flowOf(ResolvedDisplayCurrency(pln, true)) }
        val transactions = mockk<TransactionRepository> {
            coEvery { recentCategoryIds(any()) } coAnswers { recentCategories.await(); emptyList() }
            coEvery { defaultAccountId() } returns 1L
            coEvery { create(capture(transactionsSaved), any()) } coAnswers { onSave(); 1L }
        }
        val transfers = mockk<TransferRepository> {
            coEvery { recentCategoryIds(any()) } returns emptyList()
            coEvery { create(capture(transfersSaved), any()) } coAnswers { onSave(); 1L }
        }
        val source = mockk<AccountPickerSource> { every { observe() } returns flowOf(pickerData) }
        val args = EditorArgs(mode, null, null, null)
        val rates = mockk<com.yehor.finora.data.repo.RateRepository> { every { observeTable() } returns flowOf(com.yehor.finora.domain.rate.RateTable.EMPTY) }
        val vm = TransactionEditViewModel(args, transactions, accounts, mockk<RecurringRepository>(), categories, tags, settings, source, rates, noEvents())
        val transferVm = TransferEditViewModel(args, transfers, accounts, categories, tags, settings, source, noEvents())
        vm.state.onEach { }.launchIn(scope + Dispatchers.Unconfined)
        transferVm.state.onEach { }.launchIn(scope + Dispatchers.Unconfined)
        return Editor(
            EditorController(
                isEdit = false,
                viewModel = vm,
                transferViewModel = transferVm,
                stateHolder = Live { vm.state.value },
                transferStateHolder = Live { transferVm.state.value },
                transferSelectedHolder = mutableStateOf(mode == EditorMode.TRANSFER),
                stageHolder = mutableStateOf(EditorStage.AMOUNT),
                transferTargetHolder = mutableStateOf(TransferTarget.SENT),
                addAnotherHolder = mutableStateOf(false),
                shelfScroll = ScrollState(0),
                snackbarHostState = SnackbarHostState(),
            ),
            vm,
            transferVm,
        )
    }

    /** Fills what a save needs besides the account. */
    private fun Editor.fillExpense(amount: String = "50") {
        vm.onAmountChange(amount)
        vm.onCategoryChange(7)
    }

    private fun names() = stored.value.map { it.account.name }

    @Test fun aNewPersonIsSelectedButNothingIsWritten() = runTest {
        val e = editor(backgroundScope)
        e.vm.onNewDebt("  Igor ", eur)
        val igor = e.controller.state.selectedAccount!!
        assertEquals("Igor", igor.name)
        assertEquals(AccountType.DEBT, igor.type)
        assertTrue(igor.isUnsaved)
        assertEquals(eur, e.controller.state.currency)
        assertTrue("the picker lists them", e.controller.state.accounts.any { it.account.id == igor.id })
        assertTrue(e.controller.hasUnsavedChanges)
        assertEquals(listOf("Bank", "Cash"), names())
    }

    @Test fun choosingAStoredAccountForgetsThePerson() = runTest {
        val e = editor(backgroundScope)
        e.vm.onNewDebt("Igor", pln)
        e.vm.onAccountChange(1)
        assertEquals(emptyList<NewDebt>(), e.controller.state.newDebts)
        assertFalse(e.controller.hasUnsavedChanges)
    }

    @Test fun savingCreatesThePersonAndTheExpenseOnTheirAccount() = runTest {
        val e = editor(backgroundScope)
        e.vm.onNewDebt("Igor", pln)
        e.fillExpense()
        e.controller.save()
        assertEquals(listOf("Bank", "Cash", "Igor"), names())
        assertEquals(3L, transactionsSaved.single().accountId)
        assertTrue(e.controller.state.saved)
    }

    @Test fun aNewPersonSurvivesKindSwitches() = runTest {
        val e = editor(backgroundScope)
        e.vm.onNewDebt("Igor", eur)
        val id = e.controller.state.selectedAccountId
        e.controller.changeMode(EditorMode.TRANSFER)
        assertEquals(id, e.controller.transferState.sourceAccountId)
        assertEquals("Igor", e.controller.transferState.sourceAccount?.name)
        assertTrue(e.controller.hasUnsavedChanges)
        e.controller.changeMode(EditorMode.INCOME)
        assertEquals(id, e.controller.state.selectedAccountId)
        assertEquals("Igor", e.controller.state.selectedAccount?.name)
        assertEquals(1, e.controller.state.newDebts.size)
    }

    @Test fun aPersonOnTheTransferTabIsStillAskedAboutOnExpense() = runTest {
        val e = editor(backgroundScope)
        e.controller.changeMode(EditorMode.TRANSFER)
        e.transferVm.onNewDebt(AccountSide.DEST, "Igor", pln)
        e.controller.changeMode(EditorMode.EXPENSE)
        assertEquals("Bank", e.controller.state.selectedAccount?.name)
        assertTrue(e.controller.hasUnsavedChanges)
    }

    @Test fun aPersonInAnotherCurrencyNeedsAReceivedAmount() = runTest {
        val e = editor(backgroundScope, EditorMode.TRANSFER)
        e.transferVm.onSourceChange(1)
        e.transferVm.onSentChange("100")
        e.transferVm.onNewDebt(AccountSide.DEST, "Igor", pln)
        assertEquals("100", e.controller.transferState.receivedText)
        e.transferVm.onNewDebt(AccountSide.DEST, "Igor", eur)
        assertEquals("", e.controller.transferState.receivedText)
        assertEquals("the first one is gone", 1, e.controller.transferState.newDebts.size)
    }

    @Test fun aNewPersonGetsTheOtherSidesCurrency() {
        val bank = accountOf(1, "Bank", AccountType.BANK).account
        val euro = bank.copy(id = 2, currency = eur)
        val both = TransferEditUiState(sourceAccountId = 1, destAccountId = 2, allAccounts = listOf(bank, euro))
        assertEquals(eur, both.newDebtCurrency(AccountSide.SOURCE))
        assertEquals(pln, both.newDebtCurrency(AccountSide.DEST))
        val onlyFrom = TransferEditUiState(sourceAccountId = 2, allAccounts = listOf(bank, euro), displayCurrency = pln)
        assertEquals(eur, onlyFrom.newDebtCurrency(AccountSide.DEST))
        assertEquals("replacing From: the currency it shows", eur, onlyFrom.newDebtCurrency(AccountSide.SOURCE))
        assertEquals(pln, TransferEditUiState(displayCurrency = pln).newDebtCurrency(AccountSide.DEST))
    }

    @Test fun swappingKeepsBothSides() = runTest {
        val e = editor(backgroundScope, EditorMode.TRANSFER)
        e.transferVm.onSourceChange(1)
        e.transferVm.onNewDebt(AccountSide.DEST, "Igor", pln)
        e.transferVm.onSwap()
        assertEquals("Igor", e.controller.transferState.sourceAccount?.name)
        assertEquals("Bank", e.controller.transferState.destAccount?.name)
    }

    @Test fun bothSidesOfATransferMayBeNew() = runTest {
        val e = editor(backgroundScope, EditorMode.TRANSFER)
        e.transferVm.onNewDebt(AccountSide.SOURCE, "Igor", pln)
        e.transferVm.onNewDebt(AccountSide.DEST, "Olga", pln)
        e.transferVm.onSentChange("30")
        e.transferVm.onCategoryChange(7)
        e.controller.save()
        assertEquals(listOf("Bank", "Cash", "Igor", "Olga"), names())
        val draft = transfersSaved.single()
        assertEquals(3L to 4L, draft.sourceAccountId to draft.destAccountId)
    }

    @Test fun saveAndAnotherContinuesWithTheCreatedDebt() = runTest {
        val e = editor(backgroundScope)
        e.vm.onNewDebt("Igor", pln)
        e.fillExpense()
        e.vm.save(createAnother = true)
        assertEquals(3L, e.controller.state.selectedAccountId)
        assertEquals(emptyList<NewDebt>(), e.controller.state.newDebts)
        assertFalse(e.controller.hasUnsavedChanges)
        e.fillExpense("20")
        e.controller.save()
        assertEquals(listOf(3L, 3L), transactionsSaved.map { it.accountId })
        assertEquals(listOf("Bank", "Cash", "Igor"), names())
    }

    /** Here the shown state always follows a change later, as it may on a busy device. */
    @Test fun saveAndAnotherDoesNotCloseTheFormWhenTheStateLags() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val e = editor(backgroundScope)
        advanceUntilIdle()
        e.fillExpense()
        advanceUntilIdle()
        e.vm.save(createAnother = true)
        advanceUntilIdle()
        assertEquals(1, transactionsSaved.size)
        assertFalse("it was a plain save", e.controller.state.saved)
        assertEquals(1, e.controller.state.savedAnotherCount)
    }

    @Test fun theNextEntryCanBeTypedAndSavedWhileRecentCategoriesLoad() = runTest {
        val e = editor(backgroundScope)
        e.fillExpense()
        recentCategories = CompletableDeferred()
        e.vm.save(createAnother = true)
        e.fillExpense("20")
        recentCategories.complete(Unit)
        assertEquals("20", e.controller.state.amountText)
        recentCategories = CompletableDeferred()
        e.vm.save(createAnother = true)
        e.fillExpense("30")
        e.controller.save()
        assertEquals(listOf(5_000L, 2_000L, 3_000L), transactionsSaved.map { it.amountMinor })
    }

    @Test fun theTransferTabLearnsThatThePersonIsSaved() = runTest {
        val e = editor(backgroundScope)
        e.vm.onNewDebt("Igor", pln)
        e.fillExpense()
        e.controller.changeMode(EditorMode.TRANSFER)
        e.controller.changeMode(EditorMode.EXPENSE)
        e.vm.save(createAnother = true)
        assertFalse("he is saved, nothing to lose", e.controller.hasUnsavedChanges)
        e.controller.changeMode(EditorMode.TRANSFER)
        assertEquals(3L, e.controller.transferState.sourceAccountId)
        assertEquals(emptyList<NewDebt>(), e.controller.transferState.newDebts)
    }

    @Test fun aSwappedPersonIsNotCreatedTwice() = runTest {
        val e = editor(backgroundScope)
        e.vm.onNewDebt("Igor", pln)
        e.fillExpense()
        e.controller.changeMode(EditorMode.TRANSFER)
        e.transferVm.onSwap()
        e.controller.changeMode(EditorMode.EXPENSE)
        e.vm.save(createAnother = true)
        e.controller.changeMode(EditorMode.TRANSFER)
        val transfer = e.controller.transferState
        assertEquals(emptyList<NewDebt>(), transfer.newDebts)
        assertEquals(3L, transfer.sourceAccountId)
        assertNull("not a second Igor", transfer.destAccountId)
    }

    @Test fun aSecondTapOnSaveDoesNothing() = runTest {
        val gate = CompletableDeferred<Unit>()
        onSave = { gate.await() }
        val e = editor(backgroundScope)
        e.vm.onNewDebt("Igor", pln)
        e.fillExpense()
        e.controller.save()
        e.controller.save()
        gate.complete(Unit)
        e.controller.save() // the form is closing
        assertEquals(1, transactionsSaved.size)
        assertEquals(listOf("Bank", "Cash", "Igor"), names())
    }

    @Test fun aSecondTapOnSaveDoesNothingForATransfer() = runTest {
        val gate = CompletableDeferred<Unit>()
        onSave = { gate.await() }
        val e = editor(backgroundScope, EditorMode.TRANSFER)
        e.transferVm.onSourceChange(1)
        e.transferVm.onNewDebt(AccountSide.DEST, "Igor", pln)
        e.transferVm.onSentChange("30")
        e.transferVm.onCategoryChange(7)
        e.controller.save()
        e.controller.save()
        gate.complete(Unit)
        e.controller.save()
        assertEquals(1, transfersSaved.size)
    }

    @Test fun aRefusedSaveKeepsThePersonAndCanBeConfirmed() = runTest {
        onSave = { throw OpeningBalanceOrderException(1, 0, 0) }
        val e = editor(backgroundScope)
        e.vm.onNewDebt("Igor", pln)
        e.fillExpense()
        e.controller.save()
        assertTrue(e.controller.state.showOpeningOrderDialog)
        assertEquals("Igor", e.controller.state.selectedAccount?.name)
        assertEquals(listOf("Bank", "Cash"), names())
        onSave = {}
        e.vm.onConfirmOpeningOrder()
        assertEquals(listOf("Bank", "Cash", "Igor"), names())
    }

    @Test fun thePickerDataReachesBothForms() = runTest {
        val e = editor(backgroundScope)
        assertSame(pickerData, e.controller.state.pickerData)
        assertSame(pickerData, e.controller.transferState.pickerData)
    }

    @Test fun peopleGetDifferentColors() = runTest {
        val e = editor(backgroundScope, EditorMode.TRANSFER)
        e.transferVm.onNewDebt(AccountSide.SOURCE, "Igor", pln)
        e.transferVm.onNewDebt(AccountSide.DEST, "Igor", pln)
        val (a, b) = e.controller.transferState.newDebts
        assertNotEquals(a.color, b.color)
    }
}
