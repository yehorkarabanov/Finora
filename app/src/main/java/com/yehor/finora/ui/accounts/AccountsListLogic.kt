package com.yehor.finora.ui.accounts

import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.analytics.BalancePoint
import com.yehor.finora.domain.analytics.Bucket
import com.yehor.finora.domain.analytics.BucketPlan
import com.yehor.finora.domain.analytics.BucketUnit
import com.yehor.finora.domain.money.AmountDecimals
import com.yehor.finora.domain.money.AmountSigns
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.shownAmount
import com.yehor.finora.domain.rate.RateConverter
import com.yehor.finora.domain.rate.RateTable
import java.time.LocalDate
import java.time.ZoneId

/**
 * Each account's share of the total, from converted balances in minor units. Negative and null balances count
 * as 0; when nothing is positive the result is empty.
 */
fun accountShares(items: List<Pair<Long, Long?>>): List<Pair<Long, Float>> {
    val positive = items.map { (id, minor) -> id to (minor ?: 0L).coerceAtLeast(0L) }
    val total = positive.sumOf { it.second.toDouble() }
    if (total <= 0.0) return emptyList()
    return positive.map { (id, minor) -> id to (minor / total).toFloat() }
}

/** Every active account's balance converted to [display]; null when it cannot be converted (no rate, overflow). */
fun convertedBalances(
    active: List<AccountWithBalance>,
    display: Currency,
    table: RateTable,
    now: Long,
): List<Pair<Long, Long?>> {
    val converter = RateConverter(table, now)
    return active.map { item ->
        val money = (item.balance as? Balance.Value)?.money
        item.account.id to money?.let { converter.value(listOf(it), display).total?.amountMinor }
    }
}

/** What people owe me ([owedToMe], above zero) and what I owe them ([iOwe], below zero); a zero side is null. */
data class DebtTotals(val owedToMe: Estimate?, val iOwe: Estimate?) {
    val currency: Currency get() = checkNotNull(owedToMe ?: iOwe).currency
    val estimated: Boolean get() = listOfNotNull(owedToMe, iOwe).any { it.basis.usesConversion }
}

/**
 * The two sums over [debts]: in their own currency when they share one, else converted to [display]. Null when there is
 * nothing to show or a debt could not be counted (no rate, out of range): a partial sum would be wrong.
 */
fun debtTotals(debts: List<AccountWithBalance>, display: Currency, table: RateTable, now: Long): DebtTotals? {
    val amounts = debts.map { (it.balance as? Balance.Value)?.money ?: return null }.filter { it.amountMinor != 0L }
    if (amounts.isEmpty()) return null
    val target = amounts.map { it.currency }.distinct().singleOrNull() ?: display
    val converter = RateConverter(table, now)
    val (positive, negative) = listOf(amounts.filter { it.amountMinor > 0 }, amounts.filter { it.amountMinor < 0 }).map { side ->
        if (side.isEmpty()) {
            null
        } else {
            val sum = converter.value(side, target)
            sum.total.takeIf { sum.excluded.isEmpty() } ?: return null
        }
    }
    return DebtTotals(positive, negative)
}

/** "1 155", "-40.50": the cents only when there are any; [signed] puts a plus before an amount above zero. */
fun shortAmount(minor: Long, currency: Currency, signed: Boolean, converted: Boolean = false, marked: Boolean = true): String =
    shownAmount(minor, currency, if (signed) AmountSigns.Both else AmountSigns.Minus, AmountDecimals.IfAny, converted, symbol = false, marked = marked)

/** [shortAmount] with "≈" before a converted one. */
fun shortEstimate(estimate: Estimate, signed: Boolean): String =
    shortAmount(estimate.amountMinor, estimate.currency, signed, estimate.basis.usesConversion)

/** Balance trend of one account: [sparkline] in minor units (oldest first) and the change since the month start. */
data class AccountTrend(val sparkline: List<Long>, val monthChange: Long?)

const val SPARKLINE_DAYS = 30

/** Daily buckets from 30 days ago (or the day before this month began, if earlier) to [today]. */
fun trendBuckets(today: LocalDate, zone: ZoneId): List<Bucket> {
    val monthBaseline = today.withDayOfMonth(1).minusDays(1)
    val from = minOf(today.minusDays(SPARKLINE_DAYS - 1L), monthBaseline)
    return BucketPlan.split(from, today, BucketUnit.DAY, zone)
}

/**
 * [points] are end-of-day balances. The month change is the last balance minus the balance at the end of the day
 * before [monthStart]; null when that baseline is not in the series.
 */
fun accountTrend(points: List<BalancePoint>, monthStart: LocalDate): AccountTrend {
    if (points.isEmpty()) return AccountTrend(emptyList(), null)
    val baseline = points.firstOrNull { it.bucket.fromDate == monthStart.minusDays(1) }
    val change = baseline?.let { points.last().balance.amountMinor - it.balance.amountMinor }
    return AccountTrend(points.takeLast(SPARKLINE_DAYS).map { it.balance.amountMinor }, change)
}

/**
 * [active] in [draft] order. Ids in the draft that are no longer active are dropped; active accounts missing from
 * the draft are appended in their incoming order.
 */
fun applyDraftOrder(active: List<AccountWithBalance>, draft: List<Long>): List<AccountWithBalance> {
    val byId = active.associateBy { it.account.id }
    val ordered = draft.mapNotNull { byId[it] }
    val placed = ordered.mapTo(HashSet()) { it.account.id }
    return ordered + active.filter { it.account.id !in placed }
}
