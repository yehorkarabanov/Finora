package com.yehor.finora.data.repo

import com.yehor.finora.data.db.AnalyticsQuery
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.domain.analytics.AccountFigures
import com.yehor.finora.domain.analytics.AccountPeriodRow
import com.yehor.finora.domain.analytics.BalancePoint
import com.yehor.finora.domain.analytics.BalanceSeries
import com.yehor.finora.domain.analytics.Bucket
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.NativeRow
import com.yehor.finora.domain.analytics.ResolvedPeriod
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.money.MoneyOverflowException
import com.yehor.finora.domain.operation.FilterScope
import com.yehor.finora.domain.operation.TransactionFilter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Read-only aggregates, returned as **native** rows. Conversion needs the rate table and the Display
 * Currency, so it happens in the ViewModels through `ScopeConverter`.
 *
 * A SQLite "integer overflow" is thrown as [MoneyOverflowException].
 */
@Singleton
class AnalyticsRepository @Inject constructor(
    private val db: FinoraDatabase,
    private val categoryRepository: CategoryRepository,
) {

    private fun invalidations(): Flow<Set<String>> =
        db.invalidationTracker.createFlow("operation", "ledger_entry", "operation_tag", "category", "account", "expense_split", "payment_part")

    fun observeByCategory(filter: TransactionFilter, measure: Measure): Flow<List<NativeRow>> =
        observeGrouped(filter, measure) { f, m, closure -> AnalyticsQuery.byCategory(f, m, closure) }

    fun observeByAccount(filter: TransactionFilter, measure: Measure): Flow<List<NativeRow>> =
        observeGrouped(filter, measure) { f, m, closure -> AnalyticsQuery.byAccount(f, m, closure) }

    fun observeByTag(filter: TransactionFilter, measure: Measure): Flow<List<NativeRow>> =
        observeGrouped(filter, measure) { f, m, closure -> AnalyticsQuery.byTag(f, m, closure) }

    /** [NativeRow.key] is the bucket index. */
    fun observeByBucket(filter: TransactionFilter, measure: Measure, buckets: List<Bucket>): Flow<List<NativeRow>> =
        observeGrouped(filter, measure) { f, m, closure -> AnalyticsQuery.byBucket(f, m, closure, buckets) }

    /** Null while the account does not exist. */
    fun observeAccountFigures(accountId: Long, period: ResolvedPeriod): Flow<AccountFigures?> =
        invalidations().map { figures(accountId, period) }.distinctUntilChanged()

    /** Empty while the account does not exist. Each point is the balance at the end of its bucket. */
    fun observeBalanceSeries(accountId: Long, buckets: List<Bucket>): Flow<List<BalancePoint>> =
        invalidations().map { balanceSeries(accountId, buckets) }.distinctUntilChanged()

    /** [observeBalanceSeries] for several accounts in a constant number of queries. A missing account is absent from the map. */
    fun observeBalanceSeries(accountIds: List<Long>, buckets: List<Bucket>): Flow<Map<Long, List<BalancePoint>>> =
        invalidations().map { balanceSeries(accountIds, buckets) }.distinctUntilChanged()

    /** One row per account, archived included. */
    fun observeAccountsOverview(period: ResolvedPeriod): Flow<List<AccountPeriodRow>> =
        combine(invalidations(), db.accountDao().observeAll()) { _, accounts ->
            val overview = guarded { db.operationDao().overview(AnalyticsQuery.accountsOverview(period.from, period.toExclusive)) }
                .groupBy { it.accountId }
            accounts.map { account ->
                val currency = currency(account.currencyCode)
                val rows = overview[account.id].orEmpty()
                var income = Money.zero(currency)
                var expense = Money.zero(currency)
                var net = Money.zero(currency)
                for (row in rows) {
                    val amount = Money(row.totalMinor, currency)
                    net += amount
                    when (row.opType) {
                        "INCOME" -> income += amount
                        // A positive entry is a share in an expense paid from another account.
                        "EXPENSE" -> if (row.positive == 0) expense -= amount + Money(row.forOthersMinor, currency)
                    }
                }
                AccountPeriodRow(account.id, income, expense, net)
            }
        }.distinctUntilChanged()

    private fun observeGrouped(
        filter: TransactionFilter,
        measure: Measure,
        build: (TransactionFilter, Measure, Set<Long>) -> androidx.sqlite.db.SimpleSQLiteQuery,
    ): Flow<List<NativeRow>> =
        combine(invalidations(), categoryRepository.observeAll()) { _, categories ->
            val closure = FilterScope.categoryClosure(filter, CategoryTree(categories))
            guarded { db.operationDao().aggregates(build(filter, measure, closure)) }.map { row ->
                NativeRow(row.key, Money(row.totalMinor, currency(row.currencyCode)), row.operationCount)
            }
        }.distinctUntilChanged()

    private suspend fun figures(accountId: Long, period: ResolvedPeriod): AccountFigures? {
        val account = db.accountDao().getById(accountId) ?: return null
        val currency = currency(account.currencyCode)
        val zero = Money.zero(currency)
        val rows = guarded { db.operationDao().figures(AnalyticsQuery.accountFigures(accountId, period.from, period.toExclusive)) }
        var income = zero
        var expense = zero
        var transfersIn = zero
        var transfersOut = zero
        var initial = zero
        var paidForOthers = zero
        var paidForOthersCount = 0
        var paidForAccount = zero
        var paidForAccountCount = 0
        for (row in rows) {
            val amount = Money(row.totalMinor, currency)
            when (row.opType) {
                "INCOME" -> income += amount
                "EXPENSE" -> if (row.positive == 1) {
                    paidForAccount += amount
                    paidForAccountCount += row.splitCount
                } else {
                    val forOthers = Money(row.forOthersMinor, currency)
                    expense -= amount + forOthers
                    paidForOthers += forOthers
                    paidForOthersCount += row.splitCount
                }
                "TRANSFER" -> if (row.positive == 1) transfersIn += amount else transfersOut -= amount
                "OPENING_BALANCE" -> initial += amount
            }
        }
        return AccountFigures(
            currency = currency,
            balanceAtStart = balanceBefore(accountId, currency, period.from),
            balanceAtEnd = balanceBefore(accountId, currency, period.toExclusive),
            income = income,
            expense = expense,
            transfersIn = transfersIn,
            transfersOut = transfersOut,
            initialBalanceInPeriod = initial,
            paidForOthers = paidForOthers,
            paidForOthersCount = paidForOthersCount,
            paidForAccount = paidForAccount,
            paidForAccountCount = paidForAccountCount,
        )
    }

    private suspend fun balanceSeries(accountId: Long, buckets: List<Bucket>): List<BalancePoint> {
        if (buckets.isEmpty()) return emptyList()
        val account = db.accountDao().getById(accountId) ?: return emptyList()
        val currency = currency(account.currencyCode)
        val start = balanceBefore(accountId, currency, buckets.first().from)
        val deltas = guarded { db.operationDao().deltas(AnalyticsQuery.balanceDeltas(accountId, buckets)) }
            .associate { it.bucketIndex to it.totalMinor }
        return BalanceSeries.build(start.amountMinor, currency, buckets, deltas)
    }

    /**
     * [balanceSeries] for several accounts with grouped queries. A missing account is absent from the map; an
     * account whose series overflows maps to an empty list.
     */
    private suspend fun balanceSeries(accountIds: List<Long>, buckets: List<Bucket>): Map<Long, List<BalancePoint>> {
        val ids = accountIds.distinct()
        if (ids.isEmpty()) return emptyMap()
        val accounts = db.accountDao().getByIds(ids)
        if (accounts.isEmpty()) return emptyMap()
        if (buckets.isEmpty()) return accounts.associate { it.id to emptyList() }
        val existing = accounts.map { it.id }
        val starts: Map<Long, Long>
        val deltas: Map<Long, Map<Int, Long>>
        try {
            starts = guarded { db.operationDao().accountLongValues(AnalyticsQuery.balancesBefore(existing, buckets.first().from)) }
                .associate { it.accountId to it.value }
            deltas = guarded { db.operationDao().accountDeltas(AnalyticsQuery.balanceDeltasByAccount(existing, buckets)) }
                .groupBy({ it.accountId }, { it.bucketIndex to it.totalMinor })
                .mapValues { it.value.toMap() }
        } catch (e: MoneyOverflowException) {
            // A grouped sum overflowed: isolate the offending account by running each one on its own.
            return existing.associateWith { id ->
                try {
                    balanceSeries(id, buckets)
                } catch (e: MoneyOverflowException) {
                    emptyList()
                }
            }
        }
        return accounts.associate { account ->
            account.id to try {
                BalanceSeries.build(
                    starts[account.id] ?: 0L, currency(account.currencyCode), buckets, deltas[account.id].orEmpty(),
                )
            } catch (e: MoneyOverflowException) {
                emptyList()
            }
        }
    }

    private suspend fun balanceBefore(accountId: Long, currency: Currency, beforeExclusive: Long): Money {
        val value = guarded { db.operationDao().longValue(AnalyticsQuery.balanceBefore(accountId, beforeExclusive)) }
            .firstOrNull()?.value ?: 0L
        return Money(value, currency)
    }

    private fun currency(code: String): Currency =
        CurrencyRegistry.findOrNull(code) ?: throw InvariantViolationException("Unknown currency $code")

    /** Maps SQLite's "integer overflow" from a SUM to [MoneyOverflowException]. */
    private suspend inline fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (e: MoneyOverflowException) {
        throw e
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        if (e.causes().any { it.message?.contains("integer overflow", ignoreCase = true) == true }) {
            throw MoneyOverflowException("Aggregate does not fit in a Long", e)
        }
        throw e
    }

    private fun Throwable.causes(): Sequence<Throwable> = generateSequence(this) { it.cause }.take(8)
}
