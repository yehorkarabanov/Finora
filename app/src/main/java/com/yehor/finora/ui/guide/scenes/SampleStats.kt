package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.analytics.PeriodState
import com.yehor.finora.ui.analytics.StatsHero
import com.yehor.finora.ui.analytics.StatsPeriodBlock
import com.yehor.finora.ui.guide.stage.Beat
import com.yehor.finora.ui.guide.stage.GuideScene
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

/** The anchor of [SamplePeriod]'s week, month and year with the name below them. */
internal const val STATS_PERIOD_ANCHOR = "stats:period"

/** Where the middle of the week, month and year is, as a part of [STATS_PERIOD_ANCHOR]'s height. */
private const val PERIOD_KINDS_Y = 0.23f

private val PeriodKinds = listOf(PeriodKind.WEEK, PeriodKind.MONTH, PeriodKind.YEAR)

/** A tap on [kind] in [SamplePeriod]. */
internal fun tapPeriod(kind: PeriodKind): Beat =
    Beat.Tap(STATS_PERIOD_ANCHOR, x = (PeriodKinds.indexOf(kind) + 0.5f) / PeriodKinds.size, y = PERIOD_KINDS_Y)

/** What one category took in a period, by its seed key, and in how many entries. */
internal class CategorySpending(val key: String, val amount: String, val count: Int)

/** What went where in the current week, month or year, the biggest first. */
internal class PeriodSpending(val kind: PeriodKind, val categories: List<CategorySpending>) {
    val total: Long get() = categories.sumOf { money(it.amount).amountMinor }

    /** The same with one more entry of [amount] euros in [key]. */
    fun plus(key: String, amount: String) = PeriodSpending(
        kind,
        categories.map { if (it.key == key) CategorySpending(key, (money(it.amount) + money(amount)).toPlainString(), it.count + 1) else it },
    )
}

internal val WeekSpending = PeriodSpending(
    PeriodKind.WEEK,
    listOf(
        CategorySpending("food", "84.50", 5),
        CategorySpending("transport", "31", 3),
        CategorySpending("entertainment", "24", 2),
        CategorySpending("health", "7.90", 1),
    ),
)

/** Adds up to the expenses Home shows for the month. */
internal val MonthSpending = PeriodSpending(
    PeriodKind.MONTH,
    listOf(
        CategorySpending("housing", "430", 1),
        CategorySpending("food", "171.60", 14),
        CategorySpending("transport", "96", 9),
        CategorySpending("entertainment", "72.40", 4),
        CategorySpending("health", "53", 3),
    ),
)

internal val YearSpending = PeriodSpending(
    PeriodKind.YEAR,
    listOf(
        CategorySpending("housing", "5160", 12),
        CategorySpending("food", "2490", 187),
        CategorySpending("travel", "1180", 6),
        CategorySpending("transport", "970", 104),
        CategorySpending("entertainment", "620", 38),
    ),
)

/** The categories of [spending] with the bar of their shares. */
@Composable
internal fun SampleSpendingByCategory(spending: PeriodSpending) = SampleCategories(
    spending.categories.map { Triple(sampleCategory(it.key), it.amount, false) },
    counts = spending.categories.map { it.count },
)

/** Week, month or year with the name of the current one, and what was spent in it as the big number. */
@Composable
internal fun GuideScene.SamplePeriod(spending: PeriodSpending) {
    val kind = spending.kind
    val today = remember { LocalDate.now() }
    val state = PeriodState(kind)
    val period = remember(kind, today) { state.resolve(today, ZoneId.systemDefault(), DayOfWeek.MONDAY) }
    StatsPeriodBlock(
        state = state,
        period = period,
        today = today,
        canShiftForward = false,
        onSelect = {},
        onShift = {},
        onOpenPicker = {},
        modifier = Modifier.anchor(STATS_PERIOD_ANCHOR),
    )
    Column {
        StatsHero(
            measure = Measure.EXPENSE,
            state = state,
            period = period,
            previous = null,
            today = today,
            total = sampleCell(spending.total),
            delta = null,
        )
    }
}
