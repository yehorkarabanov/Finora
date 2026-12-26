package com.yehor.finora

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.ExchangeRateEntity
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.FinoraDatabaseCallback
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.AnalyticsRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.data.repo.OperationRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionDraft
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.operation.TransferDraft
import com.yehor.finora.domain.rate.RateQuote
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitCalculator
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.domain.split.toWrite
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first

/**
 * The December of the split spec, in PLN: 3000 on Main card; Restaurant 180 for me, Denys and Anna; Taxi 50 for me and
 * Denys; Coffee 15; Denys pays 50 back. Main card has 2805 then, Denys owes 35 and Anna 60.
 */
class SplitFixture {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val db: FinoraDatabase = Room.inMemoryDatabaseBuilder(context, FinoraDatabase::class.java)
        .addCallback(FinoraDatabaseCallback).build()
    val operations = OperationRepository(db)
    val accounts = AccountRepository(db, operations, scope)
    val categories = CategoryRepository(db, scope, testDefaultCategoryNames())
    val settings = SettingsRepository(db.appSettingDao(), db.accountDao(), scope, context)
    val rates = RateRepository(db, settings, UnusedFrankfurterClient, scope) { 0L }
    val events = EventRepository(db, operations, accounts, categories, scope)
    val transactions = TransactionRepository(db, operations, accounts, categories, rates, settings, events)
    val analytics = AnalyticsRepository(db, categories)

    var main = 0L; var denys = 0L; var anna = 0L
    var restaurants = 0L; var transport = 0L
    var restaurant = 0L; var taxi = 0L; var coffee = 0L; var repayment = 0L

    fun day(day: Int, hour: Int = 12): Long = LocalDate.of(2026, 12, day).atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    suspend fun account(name: String, currency: String = "PLN", type: String = "DEBT", opening: Long? = null, openingDate: Long? = null) =
        accounts.create(name, currency, type, null, null, null, opening, openingDate)

    suspend fun december(): SplitFixture = apply {
        main = account("Main card", type = "BANK", opening = 300_000, openingDate = LocalDate.of(2026, 11, 1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        denys = account("Denys")
        anna = account("Anna")
        restaurants = categories.create("Restaurants", CategoryType.EXPENSE, null, null, null)
        transport = categories.create("Transport", CategoryType.EXPENSE, null, null, null)
        restaurant = expense(18_000, day(2, 21), restaurants, "Restaurant", denys, anna)
        taxi = expense(5_000, day(3, 23), transport, "Taxi", denys)
        coffee = expense(1_500, day(2, 9), restaurants, "Coffee")
        repayment = operations.insertTransfer(TransferDraft(denys, main, 5_000, 5_000, null, day(4), null))
    }

    /** An expense from Main card for me and [people], equally. */
    suspend fun expense(minor: Long, at: Long, category: Long, text: String, vararg people: Long): Long =
        transactions.create(draft(minor, at, category, text, SplitDraft(ShareRule.Equal, people.map { SplitPerson(it) })))

    suspend fun draft(
        minor: Long,
        at: Long = day(5),
        category: Long = restaurants,
        text: String? = null,
        split: SplitDraft? = null,
        payer: Long = main,
    ): TransactionDraft {
        val all = accounts.getAccounts().associateBy { it.id }
        val total = Money(minor, all.getValue(payer).currency)
        val write = split?.let {
            SplitCalculator.resolve(it, total, { id -> all.getValue(id).currency }, rates.observeTable().first()).toWrite()
        }
        return TransactionDraft(TransactionKind.EXPENSE, payer, minor, category, at, text, split = write)
    }

    suspend fun item(id: Long) = requireNotNull(transactions.observeTransaction(id).first())

    suspend fun balance(id: Long): Long = operations.balanceMinor(id)

    /** Returns once [rates] has the rate: its table is shared and still gives the previous one right after a write. */
    suspend fun rate(from: String, to: String, rate: String, date: String = "2026-12-23") {
        db.rateDao().upsertAll(listOf(ExchangeRateEntity(from, to, rate, "test", date, 0)))
        val written = RateQuote(BigDecimal(rate), LocalDate.parse(date), 0)
        rates.observeTable().first { it.directQuote(CurrencyRegistry.get(from), CurrencyRegistry.get(to)) == written }
    }

    fun close() {
        scope.cancelAndJoinBlocking()
        db.close()
    }

    companion object {
        val PLN = CurrencyRegistry.get("PLN")
        val EUR = CurrencyRegistry.get("EUR")
        fun pln(minor: Long) = Money(minor, PLN)
        fun eur(minor: Long) = Money(minor, EUR)
    }
}
