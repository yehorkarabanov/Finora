package com.yehor.finora.ui.guide.scenes

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.chart.CompareLegend
import com.yehor.finora.designsystem.chart.WaveChart
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.Period
import com.yehor.finora.domain.analytics.PeriodCalculator
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.analytics.PeriodState
import com.yehor.finora.domain.analytics.ResolvedPeriod
import com.yehor.finora.domain.analytics.TrendPoint
import com.yehor.finora.domain.analytics.delta
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.CurrencySummary
import com.yehor.finora.domain.operation.DayGroup
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.ui.analytics.BreakdownCard
import com.yehor.finora.ui.analytics.BreakdownLine
import com.yehor.finora.ui.analytics.ChartWindow
import com.yehor.finora.ui.analytics.StatsHero
import com.yehor.finora.ui.analytics.StatsPeriodBlock
import com.yehor.finora.ui.analytics.StatsTab
import com.yehor.finora.ui.analytics.StatsTabs
import com.yehor.finora.ui.analytics.StatsTiles
import com.yehor.finora.ui.analytics.StatsTrend
import com.yehor.finora.ui.analytics.TrendAxis
import com.yehor.finora.ui.analytics.TrendHeader
import com.yehor.finora.ui.analytics.accountBreakdown
import com.yehor.finora.ui.analytics.displayWindow
import com.yehor.finora.ui.analytics.periodShortName
import com.yehor.finora.ui.analytics.rangeLabel
import com.yehor.finora.ui.analytics.statsInWidgets
import com.yehor.finora.ui.analytics.trendAverage
import com.yehor.finora.ui.analytics.trendBuckets
import com.yehor.finora.ui.analytics.trendValues
import com.yehor.finora.ui.common.AccountChecklist
import com.yehor.finora.ui.guide.stage.Beat
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.navigation.Tab
import com.yehor.finora.ui.operations.RowSource
import com.yehor.finora.ui.operations.TransactionListRow
import com.yehor.finora.ui.operations.TransactionsContent
import com.yehor.finora.ui.operations.TransactionsUiState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private const val MONTH = "period:month"
private const val PERIOD = "period:name"
private const val CHART = "chart"
private const val CATEGORIES = "categories"
private const val OPTIONS = "options"
private const val COMPARE = "compare"

/** Steps of the chapter, by what they are about. */
private const val STEP_PERIOD = 0
private const val STEP_CATEGORY = 1
private const val STEP_CHART = 2
private const val STEP_COMPARE = 3

/** How far a finger pulls the chart, in parts of its width, and how far two fingers then spread on it. */
private const val PULL = 0.6f
private const val FINGERS_FROM = 0.2f
private const val FINGERS_TO = 0.6f

/** Stats from the top down: the period, a category, the chart, the comparison. */
internal val StatisticsChapter = GuideChapter(
    topic = GuideTopic.STATISTICS,
    title = R.string.guide_statistics_title,
    summary = R.string.guide_statistics_summary,
    icon = { AppIcons.NavStatistics },
    steps = listOf(
        GuideStep(
            R.string.guide_statistics_1_title,
            R.string.guide_statistics_1_text,
            beats = listOf(tap(MONTH), wait(1_000), Beat.Swipe(PERIOD, 0.25f, 0.75f)),
        ),
        GuideStep(
            R.string.guide_statistics_2_title,
            R.string.guide_statistics_2_text,
            beats = listOf(tap(spentAnchor(0)), wait(1_000), tap(spentAnchor(1))),
        ),
        GuideStep(
            R.string.guide_statistics_3_title,
            R.string.guide_statistics_3_text,
            beats = listOf(
                Beat.Swipe(CHART, 0.2f, 0.2f + PULL),
                wait(1_300),
                Beat.Pinch(CHART, FINGERS_FROM, FINGERS_TO),
            ),
        ),
        GuideStep(
            R.string.guide_statistics_4_title,
            R.string.guide_statistics_4_text,
            labels = listOf(R.string.stats_compare),
            beats = listOf(tap(OPTIONS), tap(COMPARE), wait(900), wait(2_600)),
        ),
    ),
    action = GuideAction.STATISTICS,
    picture = { StatisticsPicture() },
)

@Composable
private fun GuideScene.StatisticsPicture() {
    val today = remember { LocalDate.now() }
    val lastMonth = remember { PeriodState(PeriodKind.MONTH, offset = -1) }
    val shown = shownPeriod(lastMonth, today)
    val compare = reached(STEP_COMPARE, 2)
    val stats = remember(shown, compare, today) { SampleStats(shown, today, compare) }
    val inCategory = during(STEP_CATEGORY, 1)
    val scrollTo = CATEGORIES.takeIf { step == STEP_CATEGORY || reached(STEP_COMPARE, 4) }
    TabScreen(
        Tab.STATISTICS,
        actions = { Box(Modifier.anchor(OPTIONS)) { RoundActions(AppIcons.Filter) } },
    ) {
        ScenePage(scrollTo, spacing = FinoraSpacing.md) {
            StatsTabs(StatsTab.EXPENSES, {})
            PeriodBlock(stats)
            StatsHero(Measure.EXPENSE, stats.state, stats.period, stats.previous, today, stats.total, stats.change)
            ChartCard(stats)
            if (statsInWidgets) StatsTiles(remember(stats) { stats.trend(stats.window) }, today)
            Box(Modifier.anchor(CATEGORIES)) {
                val lines = spending(stats.total, compare)
                SpentCard(lines, open = lines.first().takeIf { inCategory }, compare)
            }
            ByAccount(inCategory)
        }
    }
    Over(during(STEP_CATEGORY, 3)) { CafeEntries(SampleStats(lastMonth, today)) }
    SceneSheet(open = during(STEP_COMPARE, 1) && !reached(STEP_COMPARE, 3)) { Options(SampleStats(lastMonth, today, compare = true)) }
}

/** What is selected at the scene's moment: the last 30 days as on a fresh start, then months, then what the chart shows. */
@Composable
private fun GuideScene.shownPeriod(lastMonth: PeriodState, today: LocalDate): PeriodState = when {
    reached(STEP_CHART, 1) && step == STEP_CHART -> {
        val month = remember(lastMonth, today) { SampleStats(lastMonth, today).window }
        val pulled = month.panned(-PULL, today)
        val seen = if (reached(STEP_CHART, 3)) pulled.zoomed(FINGERS_TO / FINGERS_FROM, 0.5f, today) else pulled
        seen.toPeriodState(DayOfWeek.MONDAY, today)
    }
    reached(STEP_PERIOD, 3) -> lastMonth
    reached(STEP_PERIOD, 1) -> PeriodState.preset(PeriodKind.MONTH)
    else -> PeriodState.lastDays(FRESH_START_DAYS, today)
}

/** What Stats opens on. */
private const val FRESH_START_DAYS = 30

// ---- Numbers ----

/** Spending per day in cents: this month, the last one, the one before. The rest of a longer month is quiet. */
private val DailySpending: List<List<Long>> = listOf(
    listOf(
        1_090L, 830, 4_200, 470, 470, 1_270, 1_740, 5_800, 2_930, 2_880, 2_590, 2_230, 1_190, 7_000,
        470, 850, 470, 1_300, 1_140, 2_280, 2_400, 8_000, 3_060, 1_980, 1_520, 1_750, 870, 460,
    ),
    listOf(
        2_040L, 2_300, 2_700, 2_330, 4_600, 1_620, 1_540, 990, 730, 470, 870, 7_200, 1_600, 2_040,
        2_460, 3_180, 2_870, 2_400, 4_100, 730, 470, 580, 7_800, 1_290, 1_850, 1_670, 2_620, 2_950,
    ),
    listOf(
        2_280L, 1_810, 1_120, 3_800, 420, 420, 860, 500, 6_600, 1_930, 1_870, 2_390, 2_650, 2_180,
        1_980, 990, 7_400, 420, 430, 950, 1_050, 1_700, 1_870, 2_550, 2_180, 4_500, 2_260, 1_820,
    ),
)

private fun spentOn(date: LocalDate, today: LocalDate): Long {
    if (date.isAfter(today)) return 0
    val monthsAgo = ChronoUnit.MONTHS.between(YearMonth.from(date), YearMonth.from(today)).toInt()
    return DailySpending[monthsAgo % DailySpending.size].getOrElse(date.dayOfMonth - 1) { 0 }
}

/**
 * [total] by category: the 660.00 of the last month as they are, another period's sum in the same parts.
 * [Spent.before] adds up to the 589.30 of the month before.
 */
@Composable
private fun spending(total: Cell, compare: Boolean): List<Spent> {
    val lastMonth = listOf(
        Spent(
            sampleCategory("food"),
            "318.40",
            operations = 11,
            before = "271.50",
            inside = listOf(
                Spent(sampleCategory("groceries"), "241.20", operations = 8),
                Spent(sampleCategory("restaurants_cafes"), "77.20", operations = 3),
                // The number of subcategories would push the change off the line.
            ).takeUnless { compare }.orEmpty(),
        ),
        Spent(sampleCategory("shopping"), "164.00", operations = 2, before = "118.00"),
        Spent(sampleCategory("transport"), "92.50", operations = 9, before = "104.80"),
        Spent(sampleCategory("entertainment"), "46.80", operations = 3, before = "52.00"),
        Spent(sampleCategory("health"), "38.30", operations = 2, before = "43.00"),
    )
    val whole = lastMonth.total().minor
    if (total.minor == whole) return lastMonth
    return lastMonth.map { Spent(it.category, Money(it.cell.minor * total.minor / whole, Eur).toPlainString(), it.operations, inside = it.inside) }
}

/** Everything Stats shows for [state], counted from the same days by the app's own rules. */
private class SampleStats(val state: PeriodState, val today: LocalDate, compare: Boolean = false) {
    val period: ResolvedPeriod = state.resolve(today, ZoneId.systemDefault(), DayOfWeek.MONDAY)
    val previous: ResolvedPeriod? =
        if (compare) PeriodCalculator.resolve(PeriodCalculator.previous(period.period), ZoneId.systemDefault(), DayOfWeek.MONDAY) else null
    val window: ChartWindow = displayWindow(period, today)
    val total: Cell = spentIn(period)
    val change = previous?.let { delta(total.estimate, spentIn(it).estimate) }

    /** The chart of [window], with the previous period behind it when they are compared. */
    fun trend(window: ChartWindow = this.window): StatsTrend {
        val zone = ZoneId.systemDefault()
        val seen = PeriodCalculator.resolve(Period(PeriodKind.CUSTOM, window.start, window.end), zone, DayOfWeek.MONDAY)
        val (unit, buckets) = trendBuckets(seen, zone, previousUnit = null)
        val points = buckets.map { TrendPoint(it, sampleCell(spentOn(it.fromDate, today), count = 1)) }
        return StatsTrend(
            window = window,
            measure = Measure.EXPENSE,
            unit = unit,
            buckets = buckets,
            values = trendValues(points, today),
            compare = previous?.let { before ->
                buckets.indices.map { day ->
                    before.fromDate.plusDays(day.toLong()).takeUnless { it.isAfter(before.toDateInclusive) }?.let { spentOn(it, today) }
                }
            },
            average = trendAverage(points, today, Eur),
            currency = Eur,
            base = TransactionFilter(),
        )
    }

    private fun spentIn(period: ResolvedPeriod): Cell {
        val days = generateSequence(period.fromDate) { it.plusDays(1) }.takeWhile { !it.isAfter(period.toDateInclusive) }
        return sampleCell(days.sumOf { spentOn(it, today) })
    }
}

// ---- Parts of the screen ----

@Composable
private fun GuideScene.PeriodBlock(stats: SampleStats) {
    Box {
        StatsPeriodBlock(
            stats.state,
            stats.period,
            stats.today,
            canShiftForward = stats.state.canShiftForward(stats.today, ZoneId.systemDefault(), DayOfWeek.MONDAY),
            onSelect = {},
            onShift = {},
            onOpenPicker = {},
        )
        Column(Modifier.matchParentSize(), verticalArrangement = if (statsInWidgets) Arrangement.spacedBy(-FinoraSize.touch) else Arrangement.SpaceBetween) {
            // In one pill the finger goes to the calendar, where "This month" is.
            if (statsInWidgets) {
                StandIn(MONTH, Modifier.size(FinoraSize.touch))
            } else {
                Row {
                    Spacer(Modifier.weight(1f))
                    StandIn(MONTH, Modifier.weight(1f).height(FinoraSize.touch))
                    Spacer(Modifier.weight(1f))
                }
            }
            StandIn(PERIOD, Modifier.fillMaxWidth().height(FinoraSize.touch).padding(horizontal = FinoraSize.touch))
        }
    }
}

/** The trend card. While the third step's fingers are on it the wave moves with them, as in the app. */
@Composable
private fun GuideScene.ChartCard(stats: SampleStats) {
    val pulling = step == STEP_CHART && beat == 0
    val pinching = step == STEP_CHART && beat == 2
    val touched = pulling || pinching
    val window by remember(stats, pulling, pinching) {
        derivedStateOf {
            when {
                pulling -> stats.window.panned(-pulledDays(stats).toFloat() / stats.window.days, stats.today)
                pinching -> stats.window.zoomed(pinched, 0.5f, stats.today)
                else -> stats.window
            }
        }
    }
    val trend = remember(stats, window) { stats.trend(window) }
    val previous = stats.previous
    GroupedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = FinoraSpacing.md)) {
            TrendHeader(trend, Modifier.padding(horizontal = FinoraSpacing.lg), showAverage = !statsInWidgets)
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = FinoraSpacing.lg)
                    .padding(top = FinoraSpacing.sm)
                    .height(Dimens.Analytics.WaveChartHeight)
                    .anchor(CHART),
            ) {
                WaveChart(
                    trend.values,
                    Modifier.fillMaxSize(),
                    compare = trend.compare,
                    label = { "" },
                    // Between two whole days the drawn wave slides the rest of the way.
                    slide = { if (pulling) dragged(CHART) - pulledDays(stats).toFloat() / stats.window.days else 0f },
                    live = !still,
                    // Values that change under the fingers must not draw in again.
                    movedAt = { if (touched) SystemClock.uptimeMillis() else Long.MIN_VALUE / 2 },
                )
            }
            TrendAxis(trend, stats.today, Modifier.padding(horizontal = FinoraSpacing.lg, vertical = FinoraSpacing.xs))
            if (previous != null) {
                CompareLegend(
                    periodShortName(stats.period, stats.today),
                    periodShortName(previous, stats.today),
                    Modifier.padding(horizontal = FinoraSpacing.lg).padding(top = FinoraSpacing.sm),
                )
            }
        }
    }
}

/** Whole days the finger has pulled into the picture so far. */
private fun GuideScene.pulledDays(stats: SampleStats): Int = (dragged(CHART) * stats.window.days).toInt()

/** Which accounts the last month's money came from, or the part of it that is in Food. */
@Composable
private fun ByAccount(inCategory: Boolean) {
    val accounts = sampleAccounts()
    val lines = (if (inCategory) listOf("290.40", "28.00") else listOf("512.60", "147.40")).map { sampleCell(money(it).amountMinor) }
    val total = sampleCell(lines.sumOf { it.minor })
    BreakdownCard(
        stringResource(if (inCategory) R.string.stats_accounts_in_category else R.string.stats_by_account),
        accountBreakdown(
            listOf(accounts.card, accounts.cash).zip(lines) { account, cell -> BreakdownLine(account.id, cell, cell.partOf(total)) },
            listOf(accounts.card, accounts.cash),
            {},
        ),
    )
}

/** What the filter button opens. */
@Composable
private fun GuideScene.Options(stats: SampleStats) {
    val accounts = sampleAccounts()
    GroupedCard(Modifier.fillMaxWidth()) {
        SwitchRow(
            stringResource(R.string.stats_compare),
            checked = reached(STEP_COMPARE, 2),
            onCheckedChange = {},
            modifier = Modifier.anchor(COMPARE),
            subtitle = stats.previous?.let { stringResource(R.string.stats_compare_previous, rangeLabel(it)) },
        )
    }
    TitledSection(stringResource(R.string.stats_tab_accounts)) {
        GroupedCard(Modifier.fillMaxWidth()) {
            AccountChecklist(listOf(accounts.card, accounts.cash), AccountLayout(), emptySet(), {})
        }
    }
}

/** Where a category without subcategories leads: its own entries, which add up to its amount. */
@Composable
private fun GuideScene.CafeEntries(stats: SampleStats) {
    val accounts = sampleAccounts()
    val cafes = sampleCategory("restaurants_cafes")
    val coffee = stringResource(R.string.guide_sample_coffee)
    fun day(number: Int) = stats.period.fromDate.withDayOfMonth(number)
    val entries = listOf(
        day(23) to sampleEntry(1, stringResource(R.string.guide_sample_dinner), cafes, accounts.card, "44.50", hour = 20, minute = 10),
        day(19) to sampleEntry(2, coffee, cafes, accounts.card, "3.80", hour = 9, minute = 15),
        day(12) to sampleEntry(3, null, cafes, accounts.cash, "28.90", hour = 13, minute = 30),
    )
    val rows = entries.flatMap { (day, entry) -> listOf(TransactionListRow.Header(DayGroup.Date(day)), TransactionListRow.Entry(entry)) }
    TransactionsContent(
        state = TransactionsUiState(
            filter = TransactionFilter(
                types = setOf(OperationType.EXPENSE),
                categoryIds = setOf(cafes.id),
                from = stats.period.from,
                toExclusive = stats.period.toExclusive,
            ),
            summary = listOf(CurrencySummary(Eur, income = money("0"), expense = money("77.20"), operationCount = entries.size)),
            accounts = listOf(accounts.card, accounts.cash),
            categories = listOf(cafes),
        ),
        source = RowSource(rows.size, rows::getOrNull, rows::getOrNull, endReached = true),
        isLoading = false,
        searchInput = "",
        listState = rememberLazyListState(),
        searchFocus = remember { FocusRequester() },
        onSearchInput = {},
        onFilterChange = {},
        onClearFilters = {},
        onOpenSort = {},
        onOpenDate = {},
        onOpenCategories = {},
        onOpenTags = {},
        onOpenSection = {},
        onAdd = {},
        onOpenTransaction = {},
        onExportCsv = {},
        onBack = {},
    )
    TabBar(Tab.STATISTICS)
}
