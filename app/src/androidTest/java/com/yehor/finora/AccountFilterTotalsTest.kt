package com.yehor.finora

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.CategoryEntity
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.FinoraDatabaseCallback
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.EntryDraft
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.data.repo.OperationRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.ui.common.AccountSelection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** With one account unchecked, the sums are the same whether a debt is settled or not. */
class AccountFilterTotalsTest {
    private lateinit var db: FinoraDatabase
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var ops: OperationRepository
    private lateinit var accounts: AccountRepository
    private lateinit var transactions: TransactionRepository
    private val now = 1_700_000_000_000L

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, FinoraDatabase::class.java).addCallback(FinoraDatabaseCallback).build()
        ops = OperationRepository(db)
        accounts = AccountRepository(db, ops, appScope)
        val settings = SettingsRepository(db.appSettingDao(), db.accountDao(), appScope, context)
        val categories = CategoryRepository(db, appScope, testDefaultCategoryNames())
        transactions = TransactionRepository(
            db, ops, accounts, categories, RateRepository(db, settings, UnusedFrankfurterClient, appScope) { 0L }, settings,
            EventRepository(db, ops, accounts, categories, appScope),
        )
    }

    @After
    fun tearDown() {
        appScope.cancelAndJoinBlocking()
        db.close()
    }

    private suspend fun account(type: String) = accounts.create(type, "PLN", type, null, null, null, null, null, now)

    private suspend fun category(type: CategoryType) =
        db.categoryDao().insert(CategoryEntity(name = "c", icon = null, color = null, type = type, parentId = null, createdAt = 0))

    /** The filter a screen builds with [excluded] unchecked: from every account it knows. */
    private suspend fun expensesWithout(excluded: Long): Long {
        val universe = accounts.observeAll().first().map { it.account.id }
        val filter = TransactionFilter(accountIds = AccountSelection.toFilterIds(setOf(excluded), universe))
        return transactions.summarize(filter).single().expense.amountMinor
    }

    @Test
    fun sumsDoNotDependOnWhetherADebtIsSettled() = runBlocking {
        val bank = account("BANK")
        val cash = account("CASH")
        val denys = account("DEBT")
        val food = category(CategoryType.EXPENSE)
        ops.insertOperation(OperationType.EXPENSE, now, listOf(EntryDraft(bank, -5_000)), food, now = now)
        ops.insertOperation(OperationType.EXPENSE, now, listOf(EntryDraft(cash, -700)), food, now = now)
        ops.insertOperation(OperationType.EXPENSE, now, listOf(EntryDraft(denys, -2_000)), food, now = now)
        withTimeout(5_000) { accounts.observeAll().first { list -> list.size == 3 && list.all { it.hasEntries } } }
        assertEquals(7_000L, expensesWithout(cash))

        // I pay the 20 back: the debt is at 0 and leaves the lists.
        ops.insertOperation(
            OperationType.TRANSFER, now, listOf(EntryDraft(bank, -2_000), EntryDraft(denys, 2_000)), category(CategoryType.TRANSFER), now = now,
        )
        withTimeout(5_000) { accounts.observeLayout().first { denys in it.settledIds } }
        assertEquals(7_000L, expensesWithout(cash))
    }
}
