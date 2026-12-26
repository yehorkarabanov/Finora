package com.yehor.finora

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.AccountEntity
import com.yehor.finora.data.db.CategoryEntity
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.FinoraDatabaseCallback
import com.yehor.finora.data.rates.FetchedQuote
import com.yehor.finora.data.rates.FrankfurterClient
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.data.repo.OperationRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.operation.TransactionDraft
import com.yehor.finora.domain.operation.TransactionKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The hot reference-data flows are shared once per process: a second subscriber runs no SQL. */
class SharedFlowsTest {

    private class NoClient : FrankfurterClient("http://unused.invalid") {
        override suspend fun fetchRates(base: String, quotes: Set<String>): List<FetchedQuote> = emptyList()
    }

    private lateinit var db: FinoraDatabase
    private lateinit var scope: CoroutineScope
    private lateinit var accounts: AccountRepository
    private lateinit var categories: CategoryRepository
    private lateinit var tags: TagRepository
    private lateinit var settings: SettingsRepository
    private lateinit var rates: RateRepository
    private lateinit var transactions: TransactionRepository
    private val counter = QueryCounter()

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = counter.install(
            Room.inMemoryDatabaseBuilder(context, FinoraDatabase::class.java)
                .addCallback(FinoraDatabaseCallback)
        ).build()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val ops = OperationRepository(db)
        accounts = AccountRepository(db, ops, scope)
        categories = CategoryRepository(db, scope, testDefaultCategoryNames())
        tags = TagRepository(db, scope)
        settings = SettingsRepository(db.appSettingDao(), db.accountDao(), scope, context)
        rates = RateRepository(db, settings, NoClient(), scope) { System.currentTimeMillis() }
        transactions = TransactionRepository(db, ops, accounts, categories, rates, settings, EventRepository(db, ops, accounts, categories, scope))
    }

    @After
    fun tearDown() {
        scope.cancelAndJoinBlocking()
        db.close()
    }

    private suspend fun account(code: String = "PLN"): Long = db.accountDao().insert(
        AccountEntity(
            name = "Account $code", currencyCode = code, type = "CASH", icon = null, color = null,
            description = null, status = AccountStatus.ACTIVE, createdAt = 0L,
        )
    )

    /** Holds the first subscriber open, as a screen would, and returns once it has a value. */
    private suspend fun <T> holdFirst(flow: Flow<T>): Job {
        val got = kotlinx.coroutines.CompletableDeferred<Unit>()
        val job = scope.launch { flow.collect { got.complete(Unit) } }
        withTimeout(10_000) { got.await() }
        return job
    }

    private suspend fun <T> assertSecondSubscriberRunsNoQuery(flow: () -> Flow<T>) {
        val a = holdFirst(flow())
        counter.reset()
        flow().first()
        assertEquals(0, counter.selects())
        a.cancel()
    }

    @Test
    fun secondSubscriberRunsNoQuery_accounts() = runBlocking {
        account()
        assertSecondSubscriberRunsNoQuery { accounts.observeAll() }
    }

    @Test
    fun secondSubscriberRunsNoQuery_categories() = runBlocking {
        assertSecondSubscriberRunsNoQuery { categories.observeAll() }
    }

    @Test
    fun secondSubscriberRunsNoQuery_tagsWithUsage() = runBlocking {
        assertSecondSubscriberRunsNoQuery { tags.observeAllWithUsage() }
    }

    @Test
    fun secondSubscriberRunsNoQuery_displayCurrency() = runBlocking {
        account()
        assertSecondSubscriberRunsNoQuery { settings.displayCurrency }
    }

    @Test
    fun secondSubscriberRunsNoQuery_rateTable() = runBlocking {
        assertSecondSubscriberRunsNoQuery { rates.observeTable() }
    }

    @Test
    fun resubscribeWithinWindowRunsNoQuery() = runBlocking {
        account()
        accounts.observeAll().first()
        delay(1_000)
        counter.reset()
        accounts.observeAll().first()
        assertEquals(0, counter.selects())
    }

    @Test
    fun resubscribeAfterExpiryRequeries() = runBlocking {
        val id = account()
        val cached = accounts.observeAll().first()
        assertEquals(listOf(id), cached.map { it.account.id })
        delay(61_000)
        // No write while expired: a query can only come from the upstream restarting.
        counter.reset()
        val received = java.util.Collections.synchronizedList(mutableListOf<List<AccountWithBalance>>())
        val sub = scope.launch { accounts.observeAll().collect { received.add(it) } }
        withTimeout(10_000) { while (received.isEmpty()) delay(10) }
        // The resubscriber gets the cached value at once.
        assertEquals(cached, received.first())
        withTimeout(10_000) { while (counter.selects() == 0) delay(10) }
        sub.cancel()
        assertTrue(counter.selects() > 0)
    }

    @Test
    fun writeReachesOtherCollector() = runBlocking {
        val id = account()
        val cat = db.categoryDao().insert(
            CategoryEntity(
                name = "c", icon = null, color = null, type = CategoryType.EXPENSE, parentId = null, createdAt = 0L,
            )
        )
        val latestFlow = MutableStateFlow<List<AccountWithBalance>>(emptyList())
        val b = scope.launch { accounts.observeAll().collect { latestFlow.value = it } }
        withTimeout(10_000) { latestFlow.first { it.isNotEmpty() } }
        fun balance(): Long =
            ((latestFlow.value.first { it.account.id == id }.balance) as Balance.Value).money.amountMinor
        assertEquals(0L, balance())

        transactions.create(
            TransactionDraft(
                kind = TransactionKind.EXPENSE, accountId = id, amountMinor = 500L, categoryId = cat,
                occurredAt = 1_000L, description = "tx", tagIds = emptySet(), newTagNames = emptyList(),
            )
        )
        withTimeout(5_000) {
            latestFlow.first { list ->
                (list.firstOrNull { it.account.id == id }?.balance as? Balance.Value)?.money?.amountMinor == -500L
            }
        }
        b.cancel()
    }

    @Test
    fun overflowFallbackKeepsSharedFlowAlive() = runBlocking {
        val id = account()
        val cat = db.categoryDao().insert(
            CategoryEntity(
                name = "c", icon = null, color = null, type = CategoryType.INCOME, parentId = null, createdAt = 0L,
            )
        )
        val op = transactions.create(
            TransactionDraft(
                kind = TransactionKind.INCOME, accountId = id, amountMinor = 100L, categoryId = cat,
                occurredAt = 1_000L, description = "tx", tagIds = emptySet(), newTagNames = emptyList(),
            )
        )
        db.openHelper.writableDatabase.execSQL(
            "INSERT INTO ledger_entry (operation_id, account_id, currency_code, amount_minor, occurred_at) " +
                "VALUES ($op, $id, 'PLN', ${Long.MAX_VALUE}, 2000)"
        )
        val latestFlow = MutableStateFlow<List<AccountWithBalance>>(emptyList())
        val sub = scope.launch { accounts.observeAll().collect { latestFlow.value = it } }
        val list = withTimeout(10_000) { latestFlow.first { it.isNotEmpty() } }
        assertEquals(Balance.Overflow, list.single { it.account.id == id }.balance)
        // The shared flow survived the fallback: a later write still reaches the collector.
        val second = account("USD")
        val after = withTimeout(10_000) { latestFlow.first { l -> l.any { it.account.id == second } } }
        assertEquals(Balance.Overflow, after.single { it.account.id == id }.balance)
        assertTrue(scope.isActive)
        sub.cancel()
    }

    @Test
    fun sameInstanceEachCall() {
        assertSame(accounts.observeAll(), accounts.observeAll())
        assertSame(categories.observeAll(), categories.observeAll())
        assertSame(tags.observeAllWithUsage(), tags.observeAllWithUsage())
        assertSame(tags.observeAll(), tags.observeAll())
        assertSame(settings.displayCurrency, settings.displayCurrency)
        assertSame(rates.observeTable(), rates.observeTable())
    }
}
