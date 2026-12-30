package com.yehor.finora.ui.analytics

import androidx.annotation.Keep
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.data.repo.AnalyticsRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.analytics.AccountPeriodRow
import com.yehor.finora.domain.analytics.BucketPlan
import com.yehor.finora.domain.analytics.BucketUnit
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.analytics.CurrencyScope
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.NativeAmount
import com.yehor.finora.domain.analytics.Period
import com.yehor.finora.domain.analytics.PeriodCalculator
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.analytics.PeriodState
import com.yehor.finora.domain.analytics.Reports
import com.yehor.finora.domain.analytics.ResolvedPeriod
import com.yehor.finora.domain.analytics.ScopeConverter
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.FilterCodec
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.tag.TagMatchMode
import com.yehor.finora.ui.analytics.StatisticsViewModel.Companion.PREVIEW_THROTTLE_MS
import com.yehor.finora.ui.common.AccountSelection
import com.yehor.finora.ui.navigation.KeyedFactory
import com.yehor.finora.ui.navigation.ResettableTab
import com.yehor.finora.ui.navigation.StatisticsPreset
import com.yehor.finora.ui.navigation.TabSharing
import com.yehor.finora.ui.navigation.TabSnapshot
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.update

/** Kept: an argument of the `StatisticsPreset` navigation key. */
@Keep
enum class StatsTab { EXPENSES, INCOME, TAGS, ACCOUNTS }

/** What the user chose on the Statistics shell. Survives rotation and process death. */
data class StatsControls(
    val tab: StatsTab = StatsTab.EXPENSES,
    val excludedAccountIds: Set<Long> = emptySet(),
    val compare: Boolean = false,
    /** Entered categories from the root down. */
    val path: List<Long> = emptyList(),
    /** Types, accounts, categories, tags and match mode of the Tags tab. Dates come from the period. */
    val tagFilter: TransactionFilter = TransactionFilter(),
    val tagMeasure: Measure = Measure.EXPENSE,
)

/** Statistics controls and its own period before a re-tap reset. */
data class StatisticsSnapshot(val controls: StatsControls, val period: PeriodState) : TabSnapshot

data class FlowTab(
    val report: FlowReport,
    /** The period filter the rows were counted with. */
    val base: TransactionFilter,
    /** What the by-account and by-tag rows were counted with: [base] narrowed to the opened category. */
    val breakdownBase: TransactionFilter,
)

data class TagsTab(
    /** The full filter, with period and scope, for hand-offs to Transactions (R15). */
    val filter: TransactionFilter,
    val report: TagsReport,
    val recent: List<TransactionItem>,
)

data class AccountPeriodView(val account: Account, val row: AccountPeriodRow)

/** What all accounts together came to: the change, and the income and expenses in it. The rest of it is transfers and corrections. */
data class AccountsTotal(val net: Cell, val income: Cell, val expense: Cell)

sealed interface StatsContent {
    data class Flows(val tab: FlowTab) : StatsContent
    data class Tags(val tab: TagsTab) : StatsContent

    /** The Tags tab while no tag is picked: every tag of the period, largest first. */
    data class TagRanking(val rows: List<TagRankRow>, val measure: Measure) : StatsContent

    data class Accounts(val rows: List<AccountPeriodView>, val total: AccountsTotal) : StatsContent
}

data class StatisticsUiState(
    val loading: Boolean = true,
    val env: AnalyticsEnv? = null,
    val controls: StatsControls = StatsControls(),
    val scope: CurrencyScope? = null,
    val conversion: ConversionInfo = ConversionInfo.NONE,
    val content: StatsContent? = null,
    /** The previous period of the same kind, for the Compare label. */
    val previousPeriod: ResolvedPeriod? = null,
    /** The earliest operation date overall; the range wheels start at its year. */
    val firstDate: LocalDate? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = StatisticsViewModel.Factory::class)
class StatisticsViewModel @AssistedInject constructor(
    @Assisted private val route: StatisticsPreset,
    private val savedState: SavedStateHandle,
    private val environment: AnalyticsEnvironment,
    private val analytics: AnalyticsRepository,
    private val transactions: TransactionRepository,
) : ViewModel(), ResettableTab {

    /** The root passes `StatisticsPreset(EXPENSES)`; a preset passes its own start values. */
    @AssistedFactory interface Factory : KeyedFactory<StatisticsPreset, StatisticsViewModel>

    /** Starts at the last 30 days, so the first days of a month do not open on a near-empty chart. */
    private val periodHolder = PeriodHolder(
        savedState,
        route.period?.let(PeriodStateCodec::decode),
        today = environment::today,
        default = { today -> PeriodState.lastDays(DEFAULT_DAYS, today) },
    )

    /** The current period as a key string, for a screen opened from this one. */
    fun periodKey(): String = PeriodStateCodec.encode(periodHolder.period.value)

    /** Back to the last 30 days, and the trend preview dropped. */
    fun resetPeriod() {
        preview.value = null
        periodHolder.resetToDefault()
    }

    /** Re-tap: every control and the own period back to a fresh start; open presets and analytics stay. */
    override fun resetToDefault(): TabSnapshot? {
        val snapshot = StatisticsSnapshot(_controls.value, periodHolder.period.value)
        if (snapshot.controls == defaultControls() && snapshot.period == periodHolder.defaultState()) return null
        change { defaultControls() }
        resetPeriod()
        return snapshot
    }

    override fun restore(snapshot: TabSnapshot) {
        if (snapshot !is StatisticsSnapshot) return
        change { snapshot.controls }
        periodHolder.set(snapshot.period)
    }

    private val _controls = MutableStateFlow(restoreControls())

    /** What a fresh start shows: the key's start values (the root key is all defaults). */
    private fun defaultControls(): StatsControls {
        val argTag = route.tagId?.takeIf { it > 0 }
        return StatsControls(
            tab = route.tab,
            tagFilter = if (argTag != null) TransactionFilter(tagIds = setOf(argTag)) else TransactionFilter(),
        )
    }

    /** The key gives the start values; [savedState] keeps what the user changed since. */
    private fun restoreControls(): StatsControls {
        val default = defaultControls()
        val tab = savedState.get<String>(KEY_TAB)?.let { name -> StatsTab.entries.firstOrNull { it.name == name } }
            ?: default.tab
        val savedFilter = savedState.get<String>(KEY_TAG_FILTER)
        val tagFilter = if (savedFilter != null) FilterCodec.decode(savedFilter) else default.tagFilter
        val excluded = savedState.get<String>(KEY_EXCLUDED_ACCOUNTS).orEmpty().split(',').mapNotNull { it.toLongOrNull() }.toSet()
        return StatsControls(
            tab = tab,
            excludedAccountIds = excluded,
            compare = savedState.get<Boolean>(KEY_COMPARE) ?: default.compare,
            path = savedState.get<String>(KEY_PATH).orEmpty().split(',').mapNotNull { it.toLongOrNull() },
            tagFilter = tagFilter,
            tagMeasure = savedState.get<String>(KEY_TAG_MEASURE)
                ?.let { name -> Measure.entries.firstOrNull { it.name == name } } ?: default.tagMeasure,
        )
    }

    private fun change(block: (StatsControls) -> StatsControls) {
        _controls.update(block)
        persist(_controls.value)
    }

    private fun persist(c: StatsControls) {
        savedState[KEY_TAB] = c.tab.name
        savedState[KEY_EXCLUDED_ACCOUNTS] = c.excludedAccountIds.joinToString(",")
        savedState[KEY_COMPARE] = c.compare
        savedState[KEY_PATH] = c.path.joinToString(",")
        savedState[KEY_TAG_FILTER] = FilterCodec.encode(c.tagFilter)
        savedState[KEY_TAG_MEASURE] = c.tagMeasure.name
    }

    /** The newest environment, for turning a chart window into a period. */
    @Volatile private var latestEnv: AnalyticsEnv? = null

    private val env: Flow<AnalyticsEnv> = environment.observe(periodHolder.period)
        .onEach { latestEnv = it }
        .shareIn(viewModelScope, TabSharing, replay = 1)

    val state: StateFlow<StatisticsUiState> = combine(
        combine(env, _controls) { env, controls -> env to controls }
            .flatMapLatest { (env, controls) -> content(env, controls) },
        transactions.observeFirstDate(),
    ) { s, d -> s.copy(firstDate = d) }
        .stateIn(viewModelScope, TabSharing, StatisticsUiState())

    private val preview = MutableStateFlow<TrendPreview?>(null)

    /** The bucket unit last drawn, so a window in the 93 to 99 day band keeps it while pinching. */
    @Volatile private var lastUnit: BucketUnit? = null

    /**
     * The trend wave of Expenses or Income (null on the other tabs): the selected period or, while the
     * chart is being panned or pinched, the window under the fingers. Previews are throttled (the first
     * at once, then the latest at most every [PREVIEW_THROTTLE_MS]) so a fast gesture neither queries on
     * every frame nor waits for the fingers to stop.
     */
    val trend: StateFlow<StatsTrend?> = combine(
        env,
        _controls,
        // A StateFlow is conflated: while the delay runs, only the newest window waits.
        preview.transform { emit(it); delay(PREVIEW_THROTTLE_MS) },
    ) { env, controls, preview -> Triple(env, controls, preview) }
        .flatMapLatest { (env, controls, preview) -> trend(env, controls, preview) }
        .stateIn(viewModelScope, TabSharing, null)

    // ---- Controls ----

    /** Changing tab clears the drill-down path. */
    fun selectTab(tab: StatsTab) = change { it.copy(tab = tab, path = emptyList()) }

    /** Excluded accounts; normalized against the known accounts when they are known. */
    fun setExcludedAccounts(excluded: Set<Long>) = change { c ->
        val universe = latestEnv?.allAccounts?.map { it.id }
        c.copy(
            excludedAccountIds = if (universe != null) AccountSelection.normalize(excluded, universe) else excluded,
            path = emptyList(),
        )
    }

    fun setCompare(on: Boolean) = change { it.copy(compare = on) }

    /** Redraws the trend over [window] without changing the selected period. */
    fun previewWindow(window: ChartWindow) {
        preview.value = TrendPreview(window, latestEnv?.periodState)
    }

    /** Makes [window] the selected period: a calendar week, month or year when it is one, else a custom range. */
    fun commitWindow(window: ChartWindow) {
        val env = latestEnv ?: return
        val state = commitTarget(window, env.period, env.today, env.firstDayOfWeek) ?: return
        preview.value = TrendPreview(window, state)
        periodHolder.set(state)
        change { it.copy(path = emptyList()) }
    }

    fun enter(categoryId: Long) = change { it.copy(path = it.path + categoryId) }

    /** Goes up one level, or to [depth] entered categories when it is given. */
    fun back(depth: Int = _controls.value.path.size - 1) =
        change { it.copy(path = it.path.take(depth.coerceAtLeast(0))) }

    fun selectPeriod(kind: PeriodKind) {
        preview.value = null
        periodHolder.select(kind)
        change { it.copy(path = emptyList()) }
    }

    /** This month, or one [monthsBack] from it. */
    fun showMonth(monthsBack: Int) {
        selectPeriod(PeriodKind.MONTH)
        if (monthsBack > 0) periodHolder.shift(-monthsBack)
    }

    fun setCustomPeriod(start: LocalDate, end: LocalDate) {
        preview.value = null
        periodHolder.setCustom(start, end)
        change { it.copy(path = emptyList()) }
    }

    /**
     * The month range picked on the range wheels. One month is that month, January to the current month
     * is the whole current year (the wheels cannot reach future months), anything else a custom range
     * that ends today at the latest.
     */
    fun selectMonths(from: YearMonth, to: YearMonth) {
        val env = latestEnv ?: return
        val wholeYear = from.monthValue == 1 && from.year == to.year && to == YearMonth.from(env.today)
        val end = when {
            wholeYear -> LocalDate.of(from.year, 12, 31)
            from == to -> to.atEndOfMonth()
            else -> minOf(to.atEndOfMonth(), env.today)
        }
        preview.value = null
        periodHolder.set(ChartWindow(from.atDay(1), end).toPeriodState(env.firstDayOfWeek, env.today))
        change { it.copy(path = emptyList()) }
    }

    fun shiftPeriod(steps: Int) {
        preview.value = null
        periodHolder.shift(steps)
        change { it.copy(path = emptyList()) }
    }

    fun toggleTag(tagId: Long) = changeTags { f ->
        f.copy(tagIds = if (tagId in f.tagIds) f.tagIds - tagId else f.tagIds + tagId)
    }

    fun setTagMode(mode: TagMatchMode) = changeTags { it.copy(tagMode = mode) }

    /** Opens the stats of several tags picked on the ranking, matching any of them. */
    fun combineTags(tagIds: Set<Long>) = changeTags { it.copy(tagIds = tagIds, tagMode = TagMatchMode.ANY) }

    fun setTagMeasure(measure: Measure) = change { it.copy(tagMeasure = measure, path = emptyList()) }

    /**
     * Applies the filter sheet. The sheet's date range becomes the shared period (as a Custom
     * range) when it was changed there; everything else is kept in the Tags filter. The tags themselves are picked on screen.
     */
    fun applyTagSheet(filter: TransactionFilter, period: ResolvedPeriod) {
        val from = filter.from?.let { dateOf(it) }
        val to = filter.toExclusive?.let { dateOf(it - 1) }
        val changed = filter.from != period.from || filter.toExclusive != period.toExclusive
        if (changed && (from != null || to != null)) {
            val start = from ?: period.fromDate
            val end = to ?: period.toDateInclusive
            periodHolder.setCustom(start, end)
        }
        changeTags {
            it.copy(
                types = filter.types,
                accountIds = filter.accountIds,
                categoryIds = filter.categoryIds,
                exactCategoryIds = filter.exactCategoryIds,
                categoryExact = filter.categoryExact,
                includeUncategorized = filter.includeUncategorized,
            )
        }
    }

    private fun changeTags(block: (TransactionFilter) -> TransactionFilter) =
        change { it.copy(tagFilter = block(it.tagFilter), path = emptyList()) }

    private fun dateOf(millis: Long): LocalDate =
        java.time.Instant.ofEpochMilli(millis).atZone(environment.zone()).toLocalDate()

    // ---- Content ----

    /** The filter's account ids: empty when nothing is excluded, otherwise every account still shown. */
    private fun accountIds(env: AnalyticsEnv, controls: StatsControls): Set<Long> =
        AccountSelection.toFilterIds(controls.excludedAccountIds, env.allAccounts.map { it.id })

    private fun content(env: AnalyticsEnv, controls: StatsControls): Flow<StatisticsUiState> {
        val scope: CurrencyScope = resolveScope(accountIds(env, controls), env.allAccounts, env.display)
        val previous = if (controls.compare && controls.tab != StatsTab.ACCOUNTS) {
            PeriodCalculator.resolve(PeriodCalculator.previous(env.period.period), env.zone, env.firstDayOfWeek)
        } else {
            null
        }
        val tabContent: Flow<Pair<StatsContent, Collection<Cell>>> = when (controls.tab) {
            StatsTab.EXPENSES -> flows(env, controls, scope, Measure.EXPENSE, previous)
            StatsTab.INCOME -> flows(env, controls, scope, Measure.INCOME, previous)
            StatsTab.TAGS -> tags(env, controls, scope, previous)
            StatsTab.ACCOUNTS -> accounts(env, controls)
        }
        return tabContent.map { (content, cells) ->
            StatisticsUiState(
                loading = false,
                env = env,
                controls = controls,
                scope = scope,
                conversion = conversionInfo(cells),
                content = content,
                previousPeriod = previous,
            )
        }
    }

    private fun flows(
        env: AnalyticsEnv,
        controls: StatsControls,
        scope: CurrencyScope,
        measure: Measure,
        previous: ResolvedPeriod?,
    ): Flow<Pair<StatsContent, Collection<Cell>>> {
        val base = TransactionFilter(
            from = env.period.from,
            toExclusive = env.period.toExclusive,
            accountIds = accountIds(env, controls),
        )
        val previousBase = previous?.let {
            TransactionFilter(from = it.from, toExclusive = it.toExclusive, accountIds = accountIds(env, controls))
        }
        val path = controls.path
        val breakdownBase = AnalyticsFilters.breakdownBase(base, env.categories, path)
        val current = analytics.observeByCategory(base, measure).asRows()
        val before = previousBase?.let { analytics.observeByCategory(it, measure).asRows() } ?: flowOf(null)
        return combine(
            current,
            before,
            analytics.observeByAccount(breakdownBase, measure).asRows(),
            analytics.observeByTag(breakdownBase, measure).asRows(),
        ) { cur, prev, byAccount, byTag ->
            val report = ReportBuilder.flow(env, scope, measure, cur, prev, byAccount, byTag, path)
            StatsContent.Flows(FlowTab(report, base, breakdownBase)) to cellsOf(report)
        }
    }

    private fun trend(env: AnalyticsEnv, controls: StatsControls, preview: TrendPreview?): Flow<StatsTrend?> {
        val measure = when (controls.tab) {
            StatsTab.EXPENSES -> Measure.EXPENSE
            StatsTab.INCOME -> Measure.INCOME
            else -> return flowOf(null)
        }
        val committed = displayWindow(env.period, env.today)
        val window = shownWindow(committed, env.periodState, preview)
        // The period the window stands for (its previous one is the dashed curve) ...
        val period = if (window == committed) {
            env.period
        } else {
            window.toPeriodState(env.firstDayOfWeek, env.today).resolve(env.today, env.zone, env.firstDayOfWeek)
        }
        // ... while the buckets cover only the window: a running period stops at today.
        val visible = PeriodCalculator.resolve(Period(PeriodKind.CUSTOM, window.start, window.end), env.zone, env.firstDayOfWeek)
        val (unit, buckets) = trendBuckets(visible, env.zone, lastUnit)
        lastUnit = unit
        val previousBuckets = if (controls.compare) {
            val previous = PeriodCalculator.resolve(PeriodCalculator.previous(period.period), env.zone, env.firstDayOfWeek)
            BucketPlan.split(previous.fromDate, previous.toDateInclusive, unit, env.zone)
        } else {
            null
        }
        val scope = resolveScope(accountIds(env, controls), env.allAccounts, env.display)
        val base = TransactionFilter(
            accountIds = accountIds(env, controls),
            categoryIds = controls.path.lastOrNull()?.let { setOf(it) } ?: emptySet(),
        )
        val converter = ScopeConverter(scope, env.table, env.now)
        val before = previousBuckets?.let { analytics.observeByBucket(base, measure, it).asRows() } ?: flowOf(null)
        return combine(analytics.observeByBucket(base, measure, buckets).asRows(), before) { rows, previousRows ->
            val points = Reports.trend(buckets, rows.list(), converter)
            val compare = if (previousBuckets != null && previousRows != null) {
                val previousValues = trendValues(Reports.trend(previousBuckets, previousRows.list(), converter), env.today)
                alignPrevious(buckets, previousBuckets).map { index -> index?.let { previousValues[it] } }
            } else {
                null
            }
            StatsTrend(
                window = window,
                measure = measure,
                unit = unit,
                buckets = buckets,
                values = trendValues(points, env.today),
                compare = compare,
                average = trendAverage(points, env.today, scope.currency()),
                currency = scope.currency(),
                base = base,
            )
        }
    }

    private fun tags(
        env: AnalyticsEnv,
        controls: StatsControls,
        scope: CurrencyScope,
        previous: ResolvedPeriod?,
    ): Flow<Pair<StatsContent, Collection<Cell>>> {
        // A picked tag that was deleted since does not count (it has no chip to remove it by).
        val knownTags = env.tags.map { it.id }.toSet()
        val chosen = controls.tagFilter.let { it.copy(tagIds = it.tagIds.filter(knownTags::contains).toSet()) }
        val effectiveAccountIds = if (chosen.accountIds.isNotEmpty()) chosen.accountIds else accountIds(env, controls)
        val filter = chosen.copy(
            from = env.period.from,
            toExclusive = env.period.toExclusive,
            accountIds = effectiveAccountIds,
        )
        val measure = chosen.types.singleOrNull()?.let { type ->
            Measure.entries.firstOrNull { it.operationType() == type }
        } ?: controls.tagMeasure
        if (filter.tagIds.isEmpty()) return tagRanking(env, scope, filter, measure)
        val previousFilter = previous?.let { filter.copy(from = it.from, toExclusive = it.toExclusive) }
        val (unit, buckets) = BucketPlan.auto(env.period, env.zone)

        fun totals(f: TransactionFilter) = combine(
            analytics.observeByCategory(f, Measure.INCOME).asRows(),
            analytics.observeByCategory(f, Measure.EXPENSE).asRows(),
            analytics.observeByCategory(f, Measure.TRANSFER).asRows(),
        ) { income, expense, transfer -> Triple(income, expense, transfer) }

        val currentTotals = totals(filter)
        val previousTotals = previousFilter?.let { totals(it) } ?: flowOf(null)
        val measureRows = analytics.observeByCategory(filter, measure).asRows()
        val previousMeasureRows = previousFilter?.let { analytics.observeByCategory(it, measure).asRows() } ?: flowOf(null)
        val byAccount = analytics.observeByAccount(filter, measure).asRows()
        val byDate = analytics.observeByBucket(filter, measure, buckets).asRows()
        val recent = transactions.observeRecent(filter, TAG_RECENT)

        val reports = combine(currentTotals, previousTotals, measureRows, previousMeasureRows) { t, pt, rows, prevRows ->
            TagParts(t, pt, rows, prevRows)
        }
        return combine(reports, byAccount, byDate, recent) { parts, accountRows, dateRows, items ->
            val types = filter.types
            val figures = ReportBuilder.figures(env, scope, types, parts.totals.first, parts.totals.second, parts.totals.third)
            val previousFigures = parts.previousTotals?.let {
                ReportBuilder.figures(env, scope, types, it.first, it.second, it.third)
            }
            val category = ReportBuilder.category(env, scope, measure, parts.rows, parts.previousRows, controls.path)
            val converter = ScopeConverter(scope, env.table, env.now)
            val report = TagsReport(
                figures = figures,
                previous = previousFigures,
                measure = measure,
                category = category,
                byAccount = ReportBuilder.breakdown(accountRows, converter, category.total),
                byDate = Reports.trend(buckets, dateRows.list(), converter),
                dateUnit = unit,
            )
            val cells = listOfNotNull(figures.income, figures.expense, figures.net, figures.transferred) +
                category.lines.map { it.row.cell } + report.byAccount.map { it.cell } + report.byDate.map { it.cell }
            StatsContent.Tags(TagsTab(filter, report, items)) to cells
        }
    }

    private fun tagRanking(
        env: AnalyticsEnv,
        scope: CurrencyScope,
        filter: TransactionFilter,
        measure: Measure,
    ): Flow<Pair<StatsContent, Collection<Cell>>> =
        analytics.observeByTag(filter, measure).asRows().map { rows ->
            val cells = Reports.cells(rows.list(), ScopeConverter(scope, env.table, env.now))
            val ranked = rankTags(env.tags, cells)
            val shown = ranked.map { it.cell } + listOfNotNull(ReportBuilder.OVERFLOW.takeIf { rows.overflowed })
            StatsContent.TagRanking(ranked, measure) to shown
        }

    private class TagParts(
        val totals: Triple<Rows, Rows, Rows>,
        val previousTotals: Triple<Rows, Rows, Rows>?,
        val rows: Rows,
        val previousRows: Rows?,
    )

    private fun accounts(env: AnalyticsEnv, controls: StatsControls): Flow<Pair<StatsContent, Collection<Cell>>> =
        analytics.observeAccountsOverview(env.period).map { rows ->
            // The Accounts tab has no account filter button, so it always lists every account.
            val views = accountPeriodViews(env.accounts.map { it.account }, rows)
            val scope = resolveScope(emptySet(), env.allAccounts, env.display)
            StatsContent.Accounts(views, accountsTotal(views, ScopeConverter(scope, env.table, env.now))) to emptyList()
        }

    private fun cellsOf(report: FlowReport): List<Cell> =
        listOf(report.category.total) +
            report.category.lines.map { it.row.cell } +
            report.byAccount.map { it.cell } +
            report.byTag.map { it.cell }

    companion object {
        private const val KEY_TAB = "stats_tab"
        private const val KEY_EXCLUDED_ACCOUNTS = "stats_excluded_accounts"
        private const val KEY_COMPARE = "stats_compare"
        private const val KEY_PATH = "stats_path"
        private const val KEY_TAG_FILTER = "stats_tag_filter"
        private const val KEY_TAG_MEASURE = "stats_tag_measure"
        private const val TAG_RECENT = 5
        private const val DEFAULT_DAYS = 30
        private const val PREVIEW_THROTTLE_MS = 50L
    }
}

internal fun accountsTotal(views: List<AccountPeriodView>, converter: ScopeConverter): AccountsTotal {
    fun sum(of: (AccountPeriodRow) -> Money) = converter.cell(views.map { NativeAmount(of(it.row), 0) })
    return AccountsTotal(sum { it.netChange }, sum { it.income }, sum { it.expense })
}

/** Pairs each account with its period row, in the order given (the stored order); accounts without a row are dropped. */
internal fun accountPeriodViews(accounts: List<Account>, rows: List<AccountPeriodRow>): List<AccountPeriodView> {
    val byId = rows.associateBy { it.accountId }
    return accounts.mapNotNull { account -> byId[account.id]?.let { AccountPeriodView(account, it) } }
}
