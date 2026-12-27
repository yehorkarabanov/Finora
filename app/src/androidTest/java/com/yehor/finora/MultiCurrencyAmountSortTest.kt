package com.yehor.finora

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.AccountEntity
import com.yehor.finora.data.db.CategoryEntity
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.FinoraDatabaseCallback
import com.yehor.finora.data.db.TransactionQuery
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.data.repo.OperationRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.operation.SortFactors
import com.yehor.finora.domain.operation.TransactionDraft
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.operation.TransactionSort
import com.yehor.finora.domain.operation.TransferDraft
import com.yehor.finora.domain.rate.CurrencyPair
import com.yehor.finora.domain.rate.RateQuote
import com.yehor.finora.domain.rate.RateTable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class MultiCurrencyAmountSortTest {

    private lateinit var db: FinoraDatabase
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var opRepo: OperationRepository
    private lateinit var transRepo: TransactionRepository

    private val pln = CurrencyRegistry.get("PLN")
    private val usd = CurrencyRegistry.get("USD")
    private val jpy = CurrencyRegistry.get("JPY")
    private val chf = CurrencyRegistry.get("CHF")

    private var plnAccount = 0L
    private var usdAccount = 0L
    private var jpyAccount = 0L
    private var chfAccount = 0L
    private var categoryId = 0L

    private var usdBig = 0L
    private var plnMid = 0L
    private var transfer = 0L
    private var chfToPln = 0L
    private var jpySmall = 0L
    private var chfOnly = 0L

    private val factors = SortFactors.build(
        setOf(pln, usd, jpy, chf),
        pln,
        RateTable(
            mapOf(
                CurrencyPair(usd, pln) to quote("4.0"),
                CurrencyPair(jpy, pln) to quote("0.025"),
            )
        ),
    )

    private fun quote(rate: String) = RateQuote(BigDecimal(rate), LocalDate.of(2026, 11, 6), 0L)

    @Before
    fun setUp() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, FinoraDatabase::class.java)
            .addCallback(FinoraDatabaseCallback)
            .build()
        opRepo = OperationRepository(db)
        val settings = SettingsRepository(db.appSettingDao(), db.accountDao(), appScope, context)
        transRepo = TransactionRepository(
            db,
            opRepo,
            AccountRepository(db, opRepo, appScope),
            CategoryRepository(db, appScope, testDefaultCategoryNames()),
            RateRepository(db, settings, UnusedFrankfurterClient, appScope) { 0L },
            settings,
            EventRepository(db, opRepo, AccountRepository(db, opRepo, appScope), CategoryRepository(db, appScope, testDefaultCategoryNames()), appScope),
        )
        plnAccount = insertAccount("Santander", "PLN")
        usdAccount = insertAccount("Wise", "USD")
        jpyAccount = insertAccount("Cash JPY", "JPY")
        chfAccount = insertAccount("Swiss", "CHF")
        categoryId = db.categoryDao().insert(
            CategoryEntity(name = "Misc", icon = null, color = null, type = CategoryType.EXPENSE, parentId = null, createdAt = 0L)
        )

        usdBig = expense(usdAccount, 2000L, "2026-11-01")
        plnMid = expense(plnAccount, 5000L, "2026-11-02")
        transfer = transfer(plnAccount, usdAccount, 3000L, 1000L, "2026-11-03")
        chfToPln = transfer(chfAccount, plnAccount, 99900L, 2500L, "2026-11-04")
        jpySmall = expense(jpyAccount, 1000L, "2026-11-05")
        chfOnly = expense(chfAccount, 99900L, "2026-11-06")
    }

    @After
    fun tearDown() {
        appScope.cancelAndJoinBlocking()
        db.close()
    }

    private suspend fun insertAccount(name: String, currency: String): Long = db.accountDao().insert(
        AccountEntity(name = name, currencyCode = currency, type = "BANK", icon = null, color = null, description = null, status = AccountStatus.ACTIVE, createdAt = 0L)
    )

    private fun at(date: String): Long =
        LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private suspend fun expense(accountId: Long, amountMinor: Long, date: String): Long =
        transRepo.create(
            TransactionDraft(TransactionKind.EXPENSE, accountId, amountMinor, categoryId, at(date), null, emptySet(), emptyList())
        )

    private suspend fun transfer(from: Long, to: Long, sent: Long, received: Long, date: String): Long =
        opRepo.insertTransfer(TransferDraft(from, to, sent, received, null, at(date), null))

    private suspend fun ids(
        sort: TransactionSort,
        filter: TransactionFilter = TransactionFilter(),
        scopeCurrency: String? = null,
    ): List<Long> = db.operationDao()
        .listWithDetails(TransactionQuery.build(filter, sort, emptySet(), scopeCurrency, sortFactors = factors))
        .first()
        .map { it.operation.id }

    @Test
    fun convertedDescendingWithUnconvertibleLast() = runBlocking {
        assertEquals(
            listOf(usdBig, plnMid, transfer, jpySmall, chfToPln, chfOnly),
            ids(TransactionSort.AMOUNT_DESC),
        )
    }

    @Test
    fun convertedAscendingWithUnconvertibleLast() = runBlocking {
        assertEquals(
            listOf(chfToPln, jpySmall, transfer, plnMid, usdBig, chfOnly),
            ids(TransactionSort.AMOUNT_ASC),
        )
    }

    @Test
    fun singleCurrencyScopeKeepsIntegerSort() = runBlocking {
        assertEquals(
            listOf(plnMid, transfer, chfToPln),
            ids(TransactionSort.AMOUNT_DESC, TransactionFilter(accountIds = setOf(plnAccount)), scopeCurrency = "PLN"),
        )
    }
}
