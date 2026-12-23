package com.yehor.finora

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.CategoryEntity
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.FinoraDatabaseCallback
import com.yehor.finora.data.db.InvariantChecker
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.EntryDraft
import com.yehor.finora.data.repo.OpeningBalanceOrderException
import com.yehor.finora.data.repo.OperationRepository
import com.yehor.finora.domain.account.AccountGroup
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountUsage
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.account.NewDebtIds
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.CurrencyRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

private const val DAY = 24L * 60 * 60 * 1000

/** Debts in the repository: settled state, layout, order of use, and a debt created together with its operation. */
class DebtAccountsTest {

    private lateinit var db: FinoraDatabase
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var ops: OperationRepository
    private lateinit var repo: AccountRepository

    private val now = 1_700_000_000_000L
    private val pln = CurrencyRegistry.get("PLN")

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, FinoraDatabase::class.java).addCallback(FinoraDatabaseCallback).build()
        ops = OperationRepository(db)
        repo = AccountRepository(db, ops, appScope)
    }

    @After
    fun tearDown() {
        appScope.cancelAndJoinBlocking()
        db.close()
    }

    private suspend fun account(type: AccountType, opening: Long? = null, name: String = type.name): Long =
        repo.create(name, "PLN", type.name, null, null, null, openingMinor = opening, openingDate = null, now = now)

    private suspend fun category(type: CategoryType): Long =
        db.categoryDao().insert(CategoryEntity(name = "c", icon = null, color = null, type = type, parentId = null, createdAt = 0))

    private suspend fun transfer(from: Long, to: Long, minor: Long, at: Long = now) = ops.insertOperation(
        OperationType.TRANSFER, at, listOf(EntryDraft(from, -minor), EntryDraft(to, minor)), category(CategoryType.TRANSFER), now = now,
    )

    private suspend fun expense(from: Long, minor: Long, at: Long = now) =
        ops.insertOperation(OperationType.EXPENSE, at, listOf(EntryDraft(from, -minor)), category(CategoryType.EXPENSE), now = now)

    private suspend fun accounts(until: (List<AccountWithBalance>) -> Boolean): List<AccountWithBalance> =
        withTimeout(5_000) { repo.observeAll().first(until) }

    private suspend fun layout(until: (AccountLayout) -> Boolean): AccountLayout =
        withTimeout(5_000) { repo.observeLayout().first(until) }

    private fun List<AccountWithBalance>.of(id: Long) = single { it.account.id == id }

    private fun AccountWithBalance.minor() = (balance as Balance.Value).money.amountMinor

    @Test
    fun aRepaidDebtIsSettledAndComesBack() = runBlocking {
        val bank = account(AccountType.BANK, opening = 100_000)
        val denys = account(AccountType.DEBT)
        assertFalse("created by hand, nothing recorded", accounts { it.size == 2 }.of(denys).settled)

        transfer(bank, denys, 10_000)
        transfer(denys, bank, 10_000)
        assertEquals(setOf(denys), layout { it.settledIds.isNotEmpty() }.settledIds)

        expense(denys, 500)
        assertEquals(-500L, accounts { it.of(denys).minor() == -500L }.of(denys).minor())
        assertEquals(emptySet<Long>(), layout { it.settledIds.isEmpty() }.settledIds)
    }

    @Test
    fun aSettledDebtIsKnownAlsoWhenAnotherBalanceOverflows() = runBlocking {
        val bank = account(AccountType.BANK, opening = 100)
        val denys = account(AccountType.DEBT)
        val bad = account(AccountType.CASH)
        transfer(bank, denys, 50)
        transfer(denys, bank, 50)
        // Two entries whose sum does not fit in a Long, past the repository's own check.
        repeat(2) {
            db.openHelper.writableDatabase.execSQL(
                "INSERT INTO operation(type, occurred_at, created_at, updated_at) VALUES('INCOME', $now, 0, 0)",
            )
            db.openHelper.writableDatabase.execSQL(
                "INSERT INTO ledger_entry(operation_id, account_id, currency_code, amount_minor, occurred_at) " +
                    "VALUES((SELECT MAX(id) FROM operation), $bad, 'PLN', ${Long.MAX_VALUE}, $now)",
            )
        }
        val list = accounts { list -> list.size == 3 && list.of(bad).balance == Balance.Overflow }
        assertTrue(list.of(denys).settled)
    }

    @Test
    fun aNewFormStartsWithTheLastAccountThatIsNotADebt() = runBlocking {
        val bank = account(AccountType.BANK)
        val vadym = account(AccountType.DEBT)
        expense(bank, 100, at = now - DAY)
        expense(vadym, 4_000, at = now)
        assertEquals(bank, db.operationDao().latestAccountId())
    }

    @Test
    fun onlyDebtsUsedSoFarMeansNoLatestAccount() = runBlocking {
        expense(account(AccountType.DEBT), 4_000)
        assertNull(db.operationDao().latestAccountId())
    }

    @Test
    fun usageCountsEverythingButTheOpeningBalance() = runBlocking {
        val bank = account(AccountType.BANK, opening = 1_000)
        val denys = repo.create(
            "Denys", "PLN", "DEBT", null, null, null, openingMinor = 700, openingDate = now - 90 * DAY, now = now,
        )
        db.openHelper.writableDatabase.execSQL("UPDATE operation SET occurred_at = ${now - 90 * DAY}")
        db.openHelper.writableDatabase.execSQL("UPDATE ledger_entry SET occurred_at = ${now - 90 * DAY}")
        transfer(bank, denys, 100, at = now - 40 * DAY)
        transfer(denys, bank, 50, at = now - 3 * DAY)
        expense(denys, 10, at = now - DAY)
        assertEquals(
            mapOf(denys to AccountUsage(recentCount = 2, totalCount = 3, lastUsedAt = now - DAY)),
            repo.observeDebtUsage(now).first(),
        )
    }

    @Test
    fun groupOrderDefaultsToAccountsFirst() = runBlocking {
        assertEquals(listOf(AccountGroup.ACCOUNTS, AccountGroup.DEBTS), repo.observeGroupOrder().first())
    }

    @Test
    fun savingTheOrderWritesPositionsAndGroups() = runBlocking {
        val a = account(AccountType.BANK)
        val b = account(AccountType.DEBT)
        val c = account(AccountType.DEBT)
        repo.saveOrder(listOf(c, a, b), listOf(AccountGroup.DEBTS, AccountGroup.ACCOUNTS)).join()
        assertEquals(listOf(c, a, b), repo.getAccounts().map { it.id })
        assertEquals(listOf(AccountGroup.DEBTS, AccountGroup.ACCOUNTS), repo.observeGroupOrder().first())
        assertEquals("DEBTS,ACCOUNTS", db.appSettingDao().get("account_group_order"))
    }

    private fun person(name: String = "Denys", color: Long = 0xFFDC2626) = NewDebt(NewDebtIds.next(), name, pln, color)

    @Test
    fun aNewDebtIsCreatedTogetherWithItsOperation() = runBlocking {
        val bank = account(AccountType.BANK, opening = 100_000)
        val denys = person()
        val stored = repo.withNewDebts(listOf(denys), now) { resolve ->
            assertEquals("a stored account keeps its id", bank, resolve(bank))
            transfer(bank, resolve(denys.id), 10_000)
            resolve(denys.id)
        }
        val created = accounts { it.size == 2 && it.of(stored).hasEntries }.of(stored)
        assertEquals("Denys", created.account.name)
        assertEquals(AccountType.DEBT, created.account.type)
        assertEquals("person", created.account.icon)
        assertEquals(0xFFDC2626, created.account.color)
        assertEquals(pln, created.account.currency)
        assertEquals(10_000L, created.minor())
        assertNull(db.operationDao().openingBalanceOf(stored))
        assertEquals(1, db.accountDao().getById(stored)!!.position)
        assertTrue(InvariantChecker.check(db.openHelper.writableDatabase).isEmpty())
    }

    @Test
    fun aRefusedOperationLeavesNoDebtBehind() = runBlocking {
        val bank = account(AccountType.BANK, opening = 100_000)
        val before = db.operationDao().observeAll().first().size
        val denys = person()
        try {
            repo.withNewDebts(listOf(denys), now) { resolve -> transfer(bank, resolve(denys.id), 100, at = now - 30 * DAY) }
            fail("the date is before the bank's opening balance")
        } catch (_: OpeningBalanceOrderException) {
        }
        assertEquals(listOf(bank), repo.getAccounts().map { it.id })
        assertEquals(before, db.operationDao().observeAll().first().size)
    }
}
