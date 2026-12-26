package com.yehor.finora

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.CategoryEntity
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.FinoraDatabaseCallback
import com.yehor.finora.data.db.InvariantChecker
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.EntryDraft
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.data.repo.OperationRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.RecurringRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.data.repo.TransferRepository
import com.yehor.finora.data.search.IcuNameMatcher
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.ui.common.AccountPickerSource
import com.yehor.finora.ui.navigation.EditorArgs
import com.yehor.finora.ui.operations.AccountSide
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.operations.TransactionEditUiState
import com.yehor.finora.ui.operations.TransactionEditViewModel
import com.yehor.finora.ui.operations.TransferEditUiState
import com.yehor.finora.ui.operations.TransferEditViewModel
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The transaction form over a real database: a typed name becomes a debt with the right balance, or nothing at all. */
class QuickDebtTest {
    private lateinit var db: FinoraDatabase
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var ops: OperationRepository
    private lateinit var accounts: AccountRepository
    private lateinit var categories: CategoryRepository
    private lateinit var settings: SettingsRepository
    private lateinit var transactions: TransactionRepository
    private lateinit var transfers: TransferRepository

    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")
    private var bank = 0L
    private var food = 0L
    private var salary = 0L
    private var move = 0L

    @Before
    fun setUp() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, FinoraDatabase::class.java).addCallback(FinoraDatabaseCallback).build()
        ops = OperationRepository(db)
        accounts = AccountRepository(db, ops, appScope)
        categories = CategoryRepository(db, appScope, testDefaultCategoryNames())
        settings = SettingsRepository(db.appSettingDao(), db.accountDao(), appScope, context)
        transactions = TransactionRepository(
            db, ops, accounts, categories, RateRepository(db, settings, UnusedFrankfurterClient, appScope) { 0L }, settings,
            EventRepository(db, ops, accounts, categories, appScope),
        )
        transfers = TransferRepository(db, ops, accounts, categories)
        bank = accounts.create("Bank", "PLN", "BANK", null, null, null, openingMinor = 100_000, openingDate = null)
        food = category(CategoryType.EXPENSE)
        salary = category(CategoryType.INCOME)
        move = category(CategoryType.TRANSFER)
    }

    /** A form keeps reading the database for a while after its last reader left; both must stop before it closes. */
    private val forms = mutableListOf<ViewModel>()

    @After
    fun tearDown() {
        uiScope.cancelAndJoinBlocking()
        forms.forEach { it.viewModelScope.cancelAndJoinBlocking() }
        appScope.cancelAndJoinBlocking()
        db.close()
    }

    private suspend fun category(type: CategoryType): Long =
        db.categoryDao().insert(CategoryEntity(name = "c", icon = null, color = null, type = type, parentId = null, createdAt = 0))

    private fun source() = AccountPickerSource(accounts, settings, IcuNameMatcher(Dispatchers.Default), Dispatchers.Default)

    private suspend fun expenseForm(mode: EditorMode = EditorMode.EXPENSE, edit: Long? = null): TransactionEditViewModel =
        withContext(Dispatchers.Main) {
            val recurring = RecurringRepository(db, ops, accounts, categories, TagRepository(db, appScope))
            TransactionEditViewModel(
                EditorArgs(mode, edit, null, null), transactions, accounts, recurring, categories, TagRepository(db, appScope), settings, source(),
                RateRepository(db, settings, UnusedFrankfurterClient, appScope) { 0L },
                EventRepository(db, ops, accounts, categories, appScope),
            ).also {
                forms += it
                it.state.launchIn(uiScope)
            }
        }.also { it.until { s -> s.baseline != null && s.accounts.isNotEmpty() } }

    private suspend fun transferForm(): TransferEditViewModel = withContext(Dispatchers.Main) {
        TransferEditViewModel(
            EditorArgs(EditorMode.TRANSFER, null, null, null), transfers, accounts, categories, TagRepository(db, appScope), settings, source(), EventRepository(db, ops, accounts, categories, appScope),
        ).also {
                forms += it
                it.state.launchIn(uiScope)
            }
    }.also { it.until { s -> s.baseline != null && s.allAccounts.isNotEmpty() } }

    private suspend fun TransactionEditViewModel.until(done: (TransactionEditUiState) -> Boolean) =
        withTimeout(5_000) { state.first(done) }

    private suspend fun TransferEditViewModel.until(done: (TransferEditUiState) -> Boolean) = withTimeout(5_000) { state.first(done) }

    private suspend fun onMain(block: () -> Unit) = withContext(Dispatchers.Main) { block() }

    /** "name type currency minor" of every account except the bank, then the bank's balance. */
    private suspend fun ledger(): List<String> = db.accountDao().observeAll().first().map {
        "${it.name} ${it.type} ${it.currencyCode} ${ops.balanceMinor(it.id)}"
    }

    private fun assertConsistent() = InvariantChecker.check(db.openHelper.writableDatabase).let { assertTrue("$it", it.isEmpty()) }

    @Test
    fun anExpensePaidByANewPerson() = runBlocking {
        val form = expenseForm()
        onMain {
            form.onNewDebt("Igor", pln)
            form.onAmountChange("50")
            form.onCategoryChange(food)
        }
        form.until { it.canSave && it.selectedAccount?.name == "Igor" }
        assertEquals("nothing before saving", listOf("Bank BANK PLN 100000"), ledger())
        onMain { form.save() }
        form.until { it.saved }
        assertEquals(listOf("Bank BANK PLN 100000", "Igor DEBT PLN -5000"), ledger())
        assertConsistent()
    }

    @Test
    fun anIncomeANewPersonOwes() = runBlocking {
        val form = expenseForm(EditorMode.INCOME)
        onMain {
            form.onNewDebt("Client", eur)
            form.onAmountChange("500")
            form.onCategoryChange(salary)
        }
        form.until { it.canSave && it.currency == eur }
        onMain { form.save() }
        form.until { it.saved }
        assertEquals(listOf("Bank BANK PLN 100000", "Client DEBT EUR 50000"), ledger())
    }

    @Test
    fun aLoanToANewPerson() = runBlocking {
        val form = transferForm()
        onMain {
            form.onSourceChange(bank)
            form.onNewDebt(AccountSide.DEST, "Igor", pln)
            form.onSentChange("100")
            form.onCategoryChange(move)
        }
        form.until { it.canSave && it.destAccount?.name == "Igor" }
        onMain { form.save() }
        form.until { it.saved }
        assertEquals(listOf("Bank BANK PLN 90000", "Igor DEBT PLN 10000"), ledger())
        assertConsistent()
    }

    @Test
    fun aTransferBetweenTwoNewPeople() = runBlocking {
        val form = transferForm()
        onMain {
            form.onNewDebt(AccountSide.SOURCE, "Igor", pln)
            form.onNewDebt(AccountSide.DEST, "Olga", pln)
            form.onSentChange("30")
            form.onCategoryChange(move)
        }
        form.until { it.canSave }
        onMain { form.save() }
        form.until { it.saved }
        assertEquals(listOf("Bank BANK PLN 100000", "Igor DEBT PLN -3000", "Olga DEBT PLN 3000"), ledger())
    }

    @Test
    fun aRefusedLoanCreatesNobodyUntilItIsConfirmed() = runBlocking {
        val form = transferForm()
        onMain {
            form.onSourceChange(bank)
            form.onNewDebt(AccountSide.DEST, "Igor", pln)
            form.onSentChange("100")
            form.onCategoryChange(move)
            form.onDateChange(LocalDate.now().minusDays(10)) // before the bank's opening balance
        }
        form.until { it.canSave && it.destAccount != null }
        onMain { form.save() }
        form.until { it.showOpeningOrderDialog }
        assertEquals(listOf("Bank BANK PLN 100000"), ledger())
        onMain { form.save(moveOpeningBalanceBack = true) }
        form.until { it.saved }
        assertEquals(listOf("Bank BANK PLN 90000", "Igor DEBT PLN 10000"), ledger())
    }

    @Test
    fun aSavedExpenseCanMoveToANewPersonInAnotherCurrency() = runBlocking {
        val now = System.currentTimeMillis()
        val id = ops.insertOperation(OperationType.EXPENSE, now, listOf(EntryDraft(bank, -2_000)), food, now = now)
        val form = expenseForm(edit = id)
        onMain { form.onNewDebt("Vadym", eur) }
        form.until { it.canSave && it.selectedAccount?.type == AccountType.DEBT }
        onMain { form.save() }
        form.until { it.reassignmentInfo != null }
        assertEquals(1, ledger().size)
        onMain { form.onConfirmCurrencyChange() }
        form.until { it.saved }
        assertEquals(listOf("Bank BANK PLN 100000", "Vadym DEBT EUR -2000"), ledger())
    }

    @Test
    fun savingAnotherExpenseUsesTheSamePerson() = runBlocking {
        val form = expenseForm()
        repeat(2) { round ->
            onMain {
                if (round == 0) form.onNewDebt("Igor", pln)
                form.onAmountChange("10")
                form.onCategoryChange(food)
            }
            form.until { it.canSave && it.selectedAccount?.name == "Igor" }
            onMain { form.save(createAnother = true) }
            form.until { it.savedAnotherCount == round + 1 }
        }
        assertEquals(listOf("Bank BANK PLN 100000", "Igor DEBT PLN -2000"), ledger())
    }
}
