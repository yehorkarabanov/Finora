package com.yehor.finora.ui.analytics

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.widget.DatedFigureTile
import com.yehor.finora.designsystem.component.widget.WidgetRow
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.mark
import com.yehor.finora.designsystem.theme.widgets
import com.yehor.finora.domain.analytics.BucketUnit
import com.yehor.finora.domain.analytics.Measure
import java.time.LocalDate

/** Whether Statistics is made of widgets. Its parts and its scene in the guide ask here, so they cannot drift apart. */
internal val statsInWidgets: Boolean
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.widgets

/** The day of the chart that cost the most, or brought the most, and what an average one comes to. Of a long period, months. */
@Composable
internal fun StatsTiles(trend: StatsTrend?, today: LocalDate) {
    val locale = LocalConfiguration.current.locales[0]
    val none = stringResource(R.string.analytics_none)
    val income = trend?.measure == Measure.INCOME
    val byDay = trend == null || trend.unit == BucketUnit.DAY
    val converted = trend?.average?.basis?.usesConversion == true
    val symbol = trend?.currency?.symbol
    val peak = trend?.let { largest(it.values) }
    WidgetRow(
        start = {
            val label = stringResource(
                when {
                    income && byDay -> R.string.stats_peak_day_income
                    income -> R.string.stats_peak_month_income
                    byDay -> R.string.stats_peak_day
                    else -> R.string.stats_peak_month
                },
            )
            val amount = peak?.let { trend.values[it] }?.let { wholeUnits(it, trend.currency, converted, symbol = false) }
            val date = peak?.let { bucketName(trend.buckets[it], trend.unit, today, locale) }.orEmpty()
            DatedFigureTile(
                label,
                amount ?: none,
                date,
                spoken = if (amount == null) "$label, $none" else "$label, $date, $amount $symbol",
                // The same colour as its column in the chart.
                dot = if (income) MaterialTheme.finance.income else MaterialTheme.mark,
                symbol = symbol.takeIf { amount != null },
            )
        },
        end = {
            val label = stringResource(if (byDay) R.string.home_average_day else R.string.home_average_month)
            val amount = trend?.average?.let { wholeUnits(it.amountMinor, it.currency, converted, symbol = false) }
            val begun = trend?.buckets?.count { !it.fromDate.isAfter(today) } ?: 0
            val over = if (amount == null) "" else pluralStringResource(if (byDay) R.plurals.date_range_days else R.plurals.range_months_count, begun, begun)
            DatedFigureTile(
                label,
                amount ?: none,
                over,
                spoken = if (amount == null) "$label, $none" else "$label, $amount $symbol, $over",
                symbol = symbol.takeIf { amount != null },
            )
        },
    )
}
