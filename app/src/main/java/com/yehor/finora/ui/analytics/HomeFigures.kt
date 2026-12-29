package com.yehor.finora.ui.analytics

import com.yehor.finora.domain.analytics.Bucket
import com.yehor.finora.domain.analytics.BucketUnit
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.analytics.orZero
import com.yehor.finora.domain.analytics.sumCells
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Estimate
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.ZoneId

private const val TOP_CATEGORIES = 3

/** A top-level category with everything spent in it and below it; [percent] is its part of all spending. */
data class TopCategory(val id: Long, val name: String, val color: Long?, val type: CategoryType, val percent: Int, val amount: Estimate)

/** What Home says about spending besides its total. */
data class HomeFigures(
    val unit: BucketUnit,
    val currency: Currency,
    val buckets: List<Bucket>,
    /** Spent in each bucket in minor units; null after today and where it cannot be converted. */
    val spent: List<Long?>,
    /** The bucket that cost most, the earlier one on a tie; null without spending. */
    val peak: Int?,
    /** Whole units of the currency; null when some bucket cannot be converted. */
    val average: Estimate?,
    /** Buckets without spending, today included; null when some bucket cannot be converted. */
    val quiet: Int?,
    /** Whole percent against [comparedRange]; null without something to compare with. */
    val change: Int?,
    val top: List<TopCategory>,
    /** Whether an amount of [spent] was converted. */
    val approx: Boolean,
)

/**
 * The figures of [period]. [spent] has a cell for each of its [countedBuckets], [before] is what was spent in its
 * [comparedRange], [categories] is its report at the top level. The square shows the latest buckets; average, quiet
 * buckets and change are about all that have begun.
 */
internal fun homeFigures(
    period: HomePeriod,
    today: LocalDate,
    zone: ZoneId,
    currency: Currency,
    spent: List<Cell>,
    before: Cell,
    categories: CategoryReport,
): HomeFigures {
    val all = period.countedBuckets(zone, today).second
    val (unit, buckets) = period.spendingBuckets(zone, today)
    val begun = spent.take(all.count { !it.fromDate.isAfter(today) })
    val amounts = begun.map { it.exactMinor() }
    val complete = amounts.isNotEmpty() && null !in amounts
    val total = if (complete) begun.sumCells().orZero(currency).estimate else null
    val first = all.indexOfFirst { it.fromDate == buckets.first().fromDate }
    val shown = buckets.indices.map { amounts.getOrNull(first + it) }
    return HomeFigures(
        unit = unit,
        currency = currency,
        buckets = buckets,
        spent = shown,
        peak = largest(shown),
        average = total?.let { average(it, amounts.size) },
        quiet = if (complete) amounts.count { it == 0L } else null,
        change = total?.let { change(it.amountMinor, before.exactMinor()) },
        top = categories.lines.mapNotNull { it.asTop() }.take(TOP_CATEGORIES),
        approx = conversionInfo(begun).converted,
    )
}

/** Where the largest of [amounts] is, the earlier one on a tie; null when there is none above zero. */
internal fun largest(amounts: List<Long?>): Int? = amounts.indices.filter { (amounts[it] ?: 0L) > 0L }.maxByOrNull { amounts[it] ?: 0L }

/** Zero where nothing happened; null when a part of it has no rate or it does not fit. */
internal fun Cell.exactMinor(): Long? = when {
    isEmpty -> 0L
    partial || overflowed -> null
    else -> estimate?.amountMinor
}

/** Whole units of the currency, half up. */
private fun average(total: Estimate, count: Int): Estimate? {
    val scale = total.currency.scale
    val units = BigDecimal.valueOf(total.amountMinor, scale).divide(BigDecimal(count), 0, RoundingMode.HALF_UP)
    return try {
        total.copy(amountMinor = units.movePointRight(scale).longValueExact())
    } catch (e: ArithmeticException) {
        null
    }
}

/** Null without anything to compare with, and for a change no one could read. */
private fun change(now: Long, before: Long?): Int? {
    if (before == null || before <= 0L) return null
    val percent = (BigDecimal(now) - BigDecimal(before)).multiply(BigDecimal(100)).divide(BigDecimal(before), 0, RoundingMode.HALF_UP)
    return try {
        percent.intValueExact()
    } catch (e: ArithmeticException) {
        null
    }
}

/** Null for spending without a category and for a row without an amount. */
private fun CategoryLine.asTop(): TopCategory? {
    val category = row.category ?: return null
    val amount = row.cell.estimate?.takeIf { it.amountMinor > 0L } ?: return null
    val percent = ((share ?: return null).permille + 5) / 10
    return TopCategory(category.id, category.name, category.color, category.type, percent, amount)
}
