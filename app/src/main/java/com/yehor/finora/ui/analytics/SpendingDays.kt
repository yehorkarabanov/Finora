package com.yehor.finora.ui.analytics

import com.yehor.finora.data.repo.AnalyticsRepository
import com.yehor.finora.domain.analytics.Bucket
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.analytics.PeriodState
import com.yehor.finora.domain.analytics.Reports
import com.yehor.finora.domain.analytics.ScopeConverter
import com.yehor.finora.domain.operation.TransactionFilter
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** What I spent on each day of a month, in one currency, on some accounts or on all of them. */
class SpendingDays @Inject constructor(private val environment: AnalyticsEnvironment, private val analytics: AnalyticsRepository) {

    /** A cell for each day of [month]; its [exactMinor] is null where it cannot be converted. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(month: YearMonth, accountIds: Set<Long> = emptySet()): Flow<List<Cell>> =
        environment.observe(flowOf(PeriodState.preset(PeriodKind.MONTH))).flatMapLatest { env ->
            val buckets = HomePeriod(HomeMode.DAYS, month, month).countedBuckets(env.zone, env.today).second
            val filter = TransactionFilter(from = buckets.first().from, toExclusive = buckets.last().toExclusive, accountIds = accountIds)
            val converter = ScopeConverter(resolveScope(accountIds, env.allAccounts, env.display), env.table, env.now)
            analytics.observeByBucket(filter, Measure.EXPENSE, buckets).asRows().map { bucketCells(buckets, it, converter) }
        }
}

/** [rows] by their bucket, converted; an overflow leaves nothing to say about any of them. */
internal fun bucketCells(buckets: List<Bucket>, rows: Rows, converter: ScopeConverter): List<Cell> =
    if (rows is Rows.Overflow) buckets.map { ReportBuilder.OVERFLOW } else Reports.trend(buckets, rows.list(), converter).map { it.cell }
