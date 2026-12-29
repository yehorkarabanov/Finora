package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.analytics.DrillRow
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.analytics.PeriodState
import com.yehor.finora.domain.analytics.Share
import com.yehor.finora.domain.analytics.TopSplit
import com.yehor.finora.domain.analytics.delta
import com.yehor.finora.domain.analytics.share
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.ui.analytics.BRIEF_LINES
import com.yehor.finora.ui.analytics.CategoryCard
import com.yehor.finora.ui.analytics.CategoryLine
import com.yehor.finora.ui.analytics.CategoryReport
import com.yehor.finora.ui.analytics.StatsHero
import com.yehor.finora.ui.analytics.StatsPeriodBlock
import com.yehor.finora.ui.analytics.statsInWidgets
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
internal fun GuideScene.SampleSpendingByCategory(spending: PeriodSpending) =
    SpentCard(spending.categories.map { Spent(sampleCategory(it.key), it.amount, it.count) })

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

/** What went on [category]: [amount] in [operations] entries, [before] in the period before it, and what is [inside]. */
internal class Spent(
    val category: Category,
    val amount: String,
    val operations: Int = 1,
    val before: String? = null,
    val inside: List<Spent> = emptyList(),
) {
    val cell: Cell get() = sampleCell(money(amount).amountMinor, operations)
    val cellBefore: Cell? get() = before?.let { sampleCell(money(it).amountMinor) }
}

/** The sum of the lines, as the report shows it. */
internal fun List<Spent>.total(): Cell = sampleCell(sumOf { it.cell.minor }, sumOf { it.operations })

internal val Cell.minor: Long get() = estimate?.amountMinor ?: 0L

/** The anchor of line [index] of a [SpentCard]. */
internal fun spentAnchor(index: Int): String = "spent:$index"

/**
 * The category report of Stats over [lines], the biggest first, or [open]'s subcategories with the way back above them.
 * With [compare] each line says what has changed.
 */
@Composable
internal fun GuideScene.SpentCard(lines: List<Spent>, open: Spent? = null, compare: Boolean = false) {
    val level = open?.inside ?: lines
    val total = lines.total()
    val levelTotal = level.total()
    val report = CategoryReport(
        total = total,
        previousTotal = null,
        totalDelta = null,
        levelTotal = levelTotal,
        breadcrumb = listOfNotNull(open?.category),
        lines = level.map { line ->
            CategoryLine(
                line.row(),
                line.cell.partOf(levelTotal),
                line.cellBefore.takeIf { compare },
                line.cellBefore?.takeIf { compare }?.let { delta(line.cell.estimate, it.estimate) },
            )
        },
        split = TopSplit(level.map { it.row() }, null, null),
        emptyChildren = emptyList(),
        allDirect = false,
        drillShare = if (open == null) null else levelTotal.partOf(total),
    )
    val brief = statsInWidgets
    // The card counts a category's children by their parent.
    val categories = lines.flatMap { line -> listOf(line.category) + line.inside.map { it.category.copy(parentId = line.category.id) } }
    Box {
        CategoryCard(report, Measure.EXPENSE, TransactionFilter(), compare, categories, {}, {}, {}, brief = brief)
        Column(Modifier.matchParentSize(), verticalArrangement = Arrangement.Bottom) {
            (if (brief && open == null) level.take(BRIEF_LINES) else level).indices.forEach { StandIn(spentAnchor(it), Modifier.fillMaxWidth().height(Dimens.Guide.SpentLineHeight)) }
        }
    }
}

private fun Spent.row() = DrillRow(category.id, category, cell, isDirect = false, hasChildren = inside.isNotEmpty())

/** The share of this in [whole], for the badge of its line. */
internal fun Cell.partOf(whole: Cell): Share? = estimate?.let { part -> whole.estimate?.let { share(part, it) } }
