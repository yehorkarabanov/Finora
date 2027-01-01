package com.yehor.finora

import android.net.Uri
import androidx.paging.testing.asSnapshot
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.yehor.finora.data.dataio.CsvExporter
import com.yehor.finora.data.db.AccountEntity
import com.yehor.finora.data.db.CategoryEntity
import com.yehor.finora.data.db.ExchangeRateEntity
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.FinoraDatabaseCallback
import com.yehor.finora.data.db.InvariantChecker
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.data.repo.OperationRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.dataio.CsvFormat
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.ExportSummary
import com.yehor.finora.domain.operation.RepeatSource
import com.yehor.finora.domain.operation.TransactionDraft
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.operation.TransactionSort
import com.yehor.finora.domain.operation.TransferDraft
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TransactionRepositoryTest {

    private lateinit var db: FinoraDatabase
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var transRepo: TransactionRepository
    private lateinit var categoryRepo: CategoryRepository
    private lateinit var settings: SettingsRepository

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, FinoraDatabase::class.java)
            .addCallback(FinoraDatabaseCallback)
            .build()
        val opRepo = OperationRepository(db)
        categoryRepo = CategoryRepository(db, appScope, testDefaultCategoryNames())
        settings = SettingsRepository(db.appSettingDao(), db.accountDao(), appScope, context)
        transRepo = TransactionRepository(
            db,
            opRepo,
            AccountRepository(db, opRepo, appScope),
            categoryRepo,
            RateRepository(db, settings, UnusedFrankfurterClient, appScope) { 0L },
            settings,
            EventRepository(db, opRepo, AccountRepository(db, opRepo, appScope), categoryRepo, appScope),
        )
    }

    @After
    fun tearDown() {
        appScope.cancelAndJoinBlocking()
        db.close()
    }

    @Test
    fun createAndObserveRecentAndSummarize() = runBlocking {
        val accId = db.accountDao().insert(
            AccountEntity(name = "Santander", currencyCode = "PLN", type = "BANK", icon = null, color = null, description = null, status = AccountStatus.ACTIVE, createdAt = 0L)
        )
        val catId = db.categoryDao().insert(
            CategoryEntity(name = "Groceries", icon = null, color = null, type = CategoryType.EXPENSE, parentId = null, createdAt = 0L)
        )

        val draft = TransactionDraft(
            kind = TransactionKind.EXPENSE,
            accountId = accId,
            amountMinor = 1250L,
            categoryId = catId,
            occurredAt = 1000L,
            description = "Supermarket",
            tagIds = emptySet(),
            newTagNames = listOf("Debt"),
        )
        val id = transRepo.create(draft)
        assertTrue(id > 0)

        val recent = transRepo.observeRecent(TransactionFilter(), 10).first()
        assertEquals(1, recent.size)
        val item = recent.first()
        assertEquals("Supermarket", item.description)
        assertEquals("Groceries", item.category?.name)
        assertEquals(1, item.tags.size)
        assertEquals("Debt", item.tags.first().name)

        val summaries = transRepo.summarize(TransactionFilter())
        assertEquals(1, summaries.size)
        val s = summaries.first()
        assertEquals("PLN", s.currency.code)
        assertEquals(1250L, s.expense.amountMinor)
        assertEquals(0L, s.income.amountMinor)
        assertEquals(1, s.operationCount)

        assertTrue(InvariantChecker.check(db.openHelper.writableDatabase).isEmpty())
    }

    private suspend fun insertAccount(name: String, currency: String): Long = db.accountDao().insert(
        AccountEntity(name = name, currencyCode = currency, type = "BANK", icon = null, color = null, description = null, status = AccountStatus.ACTIVE, createdAt = 0L)
    )

    private fun at(date: String): Long =
        LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test
    fun exportSummaryCountsSpanAndCurrencies() = runBlocking {
        val accId = insertAccount("Mono", "UAH")
        val catId = db.categoryDao().insert(
            CategoryEntity(name = "Food", icon = null, color = null, type = CategoryType.EXPENSE, parentId = null, createdAt = 0L)
        )
        val first = at("2026-01-03")
        val last = at("2026-11-26")
        for (time in listOf(first, last)) {
            transRepo.create(
                TransactionDraft(
                    kind = TransactionKind.EXPENSE,
                    accountId = accId,
                    amountMinor = 500L,
                    categoryId = catId,
                    occurredAt = time,
                    description = null,
                    tagIds = emptySet(),
                    newTagNames = emptyList(),
                )
            )
        }

        val summary = transRepo.exportSummary(TransactionFilter())

        assertEquals(ExportSummary(2, first, last, listOf("UAH")), summary.copy(lines = emptyList()))
    }

    @Test
    fun exportSummaryTransferListsBothCurrencies() = runBlocking {
        val uah = insertAccount("Mono", "UAH")
        val usd = insertAccount("Wise", "USD")
        OperationRepository(db).insertTransfer(
            TransferDraft(
                sourceAccountId = uah,
                destAccountId = usd,
                sentAmountMinor = 41000L,
                receivedAmountMinor = 1000L,
                categoryId = null,
                occurredAt = at("2026-11-20"),
                description = null,
            )
        )

        val summary = transRepo.exportSummary(TransactionFilter(types = setOf(OperationType.TRANSFER)))

        assertEquals(1, summary.count)
        assertEquals(listOf("UAH", "USD"), summary.currencies)
    }

    @Test
    fun exportSummaryNoAccount() = runBlocking {
        val accId = insertAccount("Mono", "UAH")
        val catId = db.categoryDao().insert(
            CategoryEntity(name = "Food", icon = null, color = null, type = CategoryType.EXPENSE, parentId = null, createdAt = 0L)
        )
        transRepo.create(
            TransactionDraft(TransactionKind.EXPENSE, accId, 500L, catId, at("2026-11-20"), null, emptySet(), emptyList())
        )

        val summary = transRepo.exportSummary(TransactionFilter(accountIds = TransactionFilter.NO_ACCOUNT))

        assertEquals(ExportSummary.EMPTY, summary)
    }

    @Test
    fun csvExportDirectOnlyParentMatchesSummary() = runBlocking {
        val accId = insertAccount("Mono", "UAH")
        val parentId = db.categoryDao().insert(
            CategoryEntity(name = "Food", icon = null, color = null, type = CategoryType.EXPENSE, parentId = null, createdAt = 0L)
        )
        val childId = db.categoryDao().insert(
            CategoryEntity(name = "Cafe", icon = null, color = null, type = CategoryType.EXPENSE, parentId = parentId, createdAt = 0L)
        )
        transRepo.create(
            TransactionDraft(TransactionKind.EXPENSE, accId, 500L, parentId, at("2026-11-20"), "parent", emptySet(), emptyList())
        )
        transRepo.create(
            TransactionDraft(TransactionKind.EXPENSE, accId, 700L, childId, at("2026-11-21"), "child", emptySet(), emptyList())
        )
        val filter = TransactionFilter(categoryIds = setOf(parentId), exactCategoryIds = setOf(parentId))

        val summary = transRepo.exportSummary(filter)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "direct-only-export.csv").apply { delete() }
        val result = CsvExporter(context, db, categoryRepo)
            .export(filter, Uri.fromFile(file), file.name, ZoneOffset.UTC)
        val rows = file.readLines(Charsets.UTF_8).drop(1).filter { it.isNotBlank() }
        file.delete()

        assertEquals(1, summary.count)
        assertEquals(summary.count, result.count)
        assertEquals(1, rows.size)
        assertTrue(rows.single().contains("parent"))
    }

    /** The first operations of the file as the export writes them: type, day, category, amount and currency. */
    private suspend fun fileBegins(filter: TransactionFilter): List<List<String>> {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "begins-export.csv").apply { delete() }
        CsvExporter(context, db, categoryRepo).export(filter, Uri.fromFile(file), file.name, ZoneOffset.UTC)
        val rows = file.readLines(Charsets.UTF_8).drop(1).filter { it.isNotBlank() }.map { it.split(",") }
        file.delete()
        return rows.take(ExportSummary.SHOWN_LINES).map { row -> listOf("type", "date", "category", "amount", "currency").map { row[CsvFormat.HEADER.indexOf(it)] } }
    }

    private suspend fun paperBegins(filter: TransactionFilter): List<List<String>> = transRepo.exportSummary(filter).lines.map { line ->
        val amount = checkNotNull(line.amount)
        listOf(line.type.name, CsvFormat.dateParts(line.occurredAt, ZoneOffset.UTC).first, line.category.orEmpty(), CsvFormat.amount(amount), amount.currency.code)
    }

    @Test
    fun theLinesOnThePaperAreTheFirstOfTheFile() = runBlocking {
        val uah = insertAccount("Mono", "UAH")
        val usd = insertAccount("Wise", "USD")
        val food = insertCategory(CategoryType.EXPENSE)
        val salary = insertCategory(CategoryType.INCOME)
        // Not in the order of the dates, and two at the same moment.
        insertExpense(uah, food, "2026-05-04")
        transRepo.create(TransactionDraft(TransactionKind.INCOME, usd, 420_000L, salary, at("2026-05-02"), null, emptySet(), emptyList()))
        insertExpense(usd, food, "2026-05-02")
        OperationRepository(db).insertTransfer(TransferDraft(uah, usd, 41_000L, 1_000L, null, at("2026-05-01"), null))
        val early = insertExpense(uah, food, "2026-04-30")
        db.openHelper.writableDatabase.execSQL("UPDATE operation SET category_id = NULL WHERE id = $early")

        val filters = listOf(
            TransactionFilter(),
            TransactionFilter(types = setOf(OperationType.EXPENSE)),
            TransactionFilter(accountIds = setOf(usd)),
            TransactionFilter(categoryIds = setOf(food)),
            TransactionFilter(includeUncategorized = true),
            TransactionFilter(from = at("2026-05-02"), toExclusive = at("2026-05-03")),
            TransactionFilter(accountIds = TransactionFilter.NO_ACCOUNT),
        )
        for (filter in filters) assertEquals("$filter", fileBegins(filter), paperBegins(filter))
        assertEquals(listOf("", "", "Cat INCOME"), paperBegins(TransactionFilter()).map { it[2] })
        assertEquals(listOf("EXPENSE", "TRANSFER", "INCOME"), paperBegins(TransactionFilter()).map { it[0] })
    }

    private suspend fun insertExpense(accountId: Long, categoryId: Long, date: String): Long =
        transRepo.create(
            TransactionDraft(TransactionKind.EXPENSE, accountId, 500L, categoryId, at(date), null, emptySet(), emptyList())
        )

    private suspend fun insertCategory(type: CategoryType): Long = db.categoryDao().insert(
        CategoryEntity(name = "Cat $type", icon = null, color = null, type = type, parentId = null, createdAt = 0L)
    )

    @Test
    fun lastRepeatableIsNullWithOnlyOpeningBalances() = runBlocking {
        AccountRepository(db, OperationRepository(db), appScope)
            .create("Mono", "UAH", "BANK", null, null, null, openingMinor = 10_000L, openingDate = at("2026-11-01"))

        assertEquals(null, transRepo.observeLastRepeatable().first())
    }

    @Test
    fun lastRepeatableIsTheLatestByDateNotByInsertion() = runBlocking {
        val accId = insertAccount("Mono", "UAH")
        val expenseCat = insertCategory(CategoryType.EXPENSE)
        val incomeCat = insertCategory(CategoryType.INCOME)
        val expenseId = insertExpense(accId, expenseCat, "2026-11-20")
        transRepo.create(
            TransactionDraft(TransactionKind.INCOME, accId, 900L, incomeCat, at("2026-11-10"), null, emptySet(), emptyList())
        )

        assertEquals(RepeatSource(expenseId, OperationType.EXPENSE), transRepo.observeLastRepeatable().first())
    }

    @Test
    fun lastRepeatableIncludesTransfers() = runBlocking {
        val uah = insertAccount("Mono", "UAH")
        val usd = insertAccount("Wise", "USD")
        insertExpense(uah, insertCategory(CategoryType.EXPENSE), "2026-11-20")
        val transferId = OperationRepository(db).insertTransfer(
            TransferDraft(
                sourceAccountId = uah,
                destAccountId = usd,
                sentAmountMinor = 41000L,
                receivedAmountMinor = 1000L,
                categoryId = null,
                occurredAt = at("2026-11-21"),
                description = null,
            )
        )

        assertEquals(RepeatSource(transferId, OperationType.TRANSFER), transRepo.observeLastRepeatable().first())
    }

    @Test
    fun aDayIsFoundWithItsRowsBefore() = runBlocking {
        val cash = insertAccount("Cash", "USD")
        val card = insertAccount("Card", "USD")
        val food = insertCategory(CategoryType.EXPENSE)
        listOf("2026-11-10", "2026-11-12", "2026-11-12", "2026-11-20").forEach { insertExpense(cash, food, it) }
        insertExpense(card, food, "2026-11-15")
        fun day(of: Int) = LocalDate.of(2026, 11, of)
        val all = TransactionFilter()
        val onCash = TransactionFilter(accountIds = setOf(cash))

        assertEquals(day(12) to day(15), transRepo.daysAround(all, day(14)))
        assertEquals("only what the filter lists", day(12) to day(20), transRepo.daysAround(onCash, day(14)))
        assertEquals("a day with operations is its own", day(10) to day(12), transRepo.daysAround(onCash, day(12)))
        assertEquals(null to day(10), transRepo.daysAround(onCash, day(1)))
        assertEquals(day(20) to null, transRepo.daysAround(onCash, day(30)))

        assertEquals("the 20th and the 15th", 2, transRepo.rowsBefore(all, TransactionSort.DATE_DESC, day(12)))
        assertEquals("the 10th", 1, transRepo.rowsBefore(all, TransactionSort.DATE_ASC, day(12)))
        assertEquals(1, transRepo.rowsBefore(onCash, TransactionSort.DATE_DESC, day(12)))
        val until = onCash.copy(toExclusive = at("2026-11-20"))
        assertEquals("the days of the filter still hold", 0, transRepo.rowsBefore(until, TransactionSort.DATE_DESC, day(12)))
    }

    // fetchedAt only drives refresh staleness; the RateRepository here is never started, so any value works.
    private suspend fun upsertUsdToPln(rate: String) {
        db.rateDao().upsertAll(listOf(ExchangeRateEntity("USD", "PLN", rate, "test", "2026-11-26", 0L)))
    }

    /** PLN 50.00 on 2026-11-20 and USD 15.00 on 2026-11-21, displayed in PLN with USD→PLN at 3.0. */
    private suspend fun mixedCurrencyExpenses(): Pair<Long, Long> {
        val plnAcc = insertAccount("Santander", "PLN")
        val usdAcc = insertAccount("Wise", "USD")
        val catId = insertCategory(CategoryType.EXPENSE)
        settings.setDisplayCurrency("PLN")
        val pln = transRepo.create(
            TransactionDraft(TransactionKind.EXPENSE, plnAcc, 5000L, catId, at("2026-11-20"), null, emptySet(), emptyList())
        )
        val usd = transRepo.create(
            TransactionDraft(TransactionKind.EXPENSE, usdAcc, 1500L, catId, at("2026-11-21"), null, emptySet(), emptyList())
        )
        upsertUsdToPln("3.0")
        return pln to usd
    }

    private suspend fun pageIds(sort: TransactionSort): List<Long> =
        transRepo.observePage(TransactionFilter(), sort).asSnapshot().map { it.id }

    /**
     * Runs [block] on one live collection of the page's ids, so a later order can only come from the
     * open flow rebuilding its pager, never from subscribing again.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun livePageIds(sort: TransactionSort, block: suspend ReceiveTurbine<List<Long>>.() -> Unit) =
        transRepo.observePage(TransactionFilter(), sort)
            .mapLatest { page -> flowOf(page).asSnapshot().map { it.id } }
            .test(timeout = 10.seconds) {
                block()
                cancelAndIgnoreRemainingEvents()
            }

    /** Skips intermediate pages; fails after the turbine timeout if [expected] never shows up. */
    private suspend fun ReceiveTurbine<List<Long>>.awaitOrder(expected: List<Long>) {
        var last: List<Long>? = null
        try {
            while (last != expected) last = awaitItem()
        } catch (e: AssertionError) {
            throw AssertionError("no page ordered $expected; last new page: ${last ?: "none"}", e)
        }
    }

    @Test
    fun amountSortFollowsRateChanges() = runBlocking {
        val (pln, usd) = mixedCurrencyExpenses()

        livePageIds(TransactionSort.AMOUNT_DESC) {
            awaitOrder(listOf(pln, usd))

            upsertUsdToPln("4.0")

            awaitOrder(listOf(usd, pln))
        }
    }

    @Test
    fun amountSortFollowsDisplayCurrency() = runBlocking {
        val (pln, usd) = mixedCurrencyExpenses()

        livePageIds(TransactionSort.AMOUNT_DESC) {
            awaitOrder(listOf(pln, usd))

            settings.setDisplayCurrency("USD")

            awaitOrder(listOf(usd, pln))
        }
    }

    @Test
    fun dateSortIgnoresRates() = runBlocking {
        val (pln, usd) = mixedCurrencyExpenses()

        assertEquals(listOf(usd, pln), pageIds(TransactionSort.DATE_DESC))

        upsertUsdToPln("4.0")

        assertEquals(listOf(usd, pln), pageIds(TransactionSort.DATE_DESC))
    }
}
