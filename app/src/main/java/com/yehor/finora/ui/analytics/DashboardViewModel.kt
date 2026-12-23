package com.yehor.finora.ui.analytics

import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.domain.analytics.PeriodState
import com.yehor.finora.domain.event.Event
import kotlinx.coroutines.flow.flowOf
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.data.repo.AnalyticsRepository
import com.yehor.finora.data.repo.RecurringRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.analytics.Bucket
import com.yehor.finora.domain.analytics.BucketUnit
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.Reports
import com.yehor.finora.domain.analytics.ScopeConverter
import com.yehor.finora.domain.analytics.UpcomingItem
import com.yehor.finora.domain.analytics.UpcomingOccurrences
import com.yehor.finora.domain.analytics.netCashFlow
import com.yehor.finora.domain.analytics.orZero
import com.yehor.finora.domain.analytics.sumCells
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.recurring.ScheduleStatus
import com.yehor.finora.ui.common.AccountSelection
import com.yehor.finora.ui.navigation.ResettableTab
import com.yehor.finora.ui.navigation.TabSharing
import com.yehor.finora.ui.navigation.TabSnapshot
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

private const val RECENT_LIMIT = 5
private const val KEY_HOME_PERIOD = "home_period"

/** Charts of recently shown pages kept warm so paging back and forth does not reload them. */
private const val CHART_CACHE_SIZE = 16

data class UpcomingState(
    val items: List<UpcomingItem> = emptyList(),
    /** Schedules that are blocked by a generation issue. */
    val attentionCount: Int = 0,
    /** False hides the whole card (PRD 11.2 "if applicable"). */
    val hasActiveSchedules: Boolean = false,
)

data class DashboardUiState(
    val loading: Boolean = true,
    val hasAccounts: Boolean = false,
    val today: LocalDate? = null,
    /** Date of the very first operation, or null with no data; the range wheels start at its year. */
    val firstDate: LocalDate? = null,
    val display: Currency? = null,
    /** The period [chart] belongs to. */
    val homePeriod: HomePeriod? = null,
    val chart: HomeChart? = null,
    /** Active accounts, for the account filter and the transfer action. */
    val accounts: List<Account> = emptyList(),
    /** How the account filter draws [accounts]. */
    val accountLayout: AccountLayout = AccountLayout(),
    /** Excluded active accounts, normalized: empty when nothing (or everything) is excluded. */
    val excludedAccountIds: Set<Long> = emptySet(),
    /** [excludedAccountIds] as a query filter: empty for all accounts, else the active accounts still shown. */
    val accountFilterIds: Set<Long> = emptySet(),
    val recent: List<TransactionItem> = emptyList(),
    val upcoming: UpcomingState = UpcomingState(),
    /** Events with something left to split, the newest first. */
    val openEvents: List<Event> = emptyList(),
) {
    /** One active account is enough for a transfer: the other side may be a new person. */
    val canTransfer: Boolean get() = accounts.isNotEmpty()
}

/** Home as it was before a re-tap reset: period and excluded accounts. */
data class DashboardSnapshot(val period: HomePeriod, val excludedAccountIds: Set<Long>) : TabSnapshot

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val environment: AnalyticsEnvironment,
    private val analytics: AnalyticsRepository,
    private val savedState: SavedStateHandle,
    transactions: TransactionRepository,
    recurring: RecurringRepository,
    events: EventRepository,
) : ViewModel(), ResettableTab {

    private val _excludedAccountIds = MutableStateFlow<Set<Long>>(emptySet())

    private val _homePeriod = MutableStateFlow(
        (parseHomePeriod(savedState.get<String>(KEY_HOME_PERIOD)) ?: defaultPeriod())
            .clampedTo(environment.today()),
    )

    /** Home's own period (not shared with Statistics). */
    val homePeriod: StateFlow<HomePeriod> = _homePeriod.asStateFlow()

    private val env: Flow<AnalyticsEnv> = environment.observe(flowOf(PeriodState()))
        .shareIn(viewModelScope, TabSharing, replay = 1)

    private val upcoming: Flow<UpcomingState> = combine(
        recurring.observeSchedules(),
        recurring.issues,
        env.map { it.today }.distinctUntilChanged(),
    ) { schedules, issues, today ->
        val items = UpcomingOccurrences.build(schedules, issues.keys, today)
        val active = schedules.any { it.nextDate != null && it.status == ScheduleStatus.ACTIVE }
        UpcomingState(items, attentionCount = issues.size, hasActiveSchedules = active)
    }

    /** The query filter for the excluded accounts; the universe is the active accounts. */
    private val accountFilterIds: Flow<Set<Long>> = combine(
        _excludedAccountIds,
        env.map { accountIds(it) }.distinctUntilChanged(),
    ) { excluded, active -> AccountSelection.toFilterIds(excluded, active) }
        .distinctUntilChanged()

    private val recent: Flow<List<TransactionItem>> = accountFilterIds.flatMapLatest { accountIds ->
        transactions.observeRecent(TransactionFilter(accountIds = accountIds), RECENT_LIMIT)
    }

    /** A cached chart flow with its own sharing scope, cancelled when the entry is evicted. */
    private class CachedChart(val job: Job, val flow: SharedFlow<HomeChart>)

    private val chartCache = object : LinkedHashMap<HomePeriod, CachedChart>(CHART_CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<HomePeriod, CachedChart>?): Boolean {
            val evict = size > CHART_CACHE_SIZE
            if (evict) eldest?.value?.job?.cancel()
            return evict
        }
    }

    private val currentChart: Flow<Pair<HomePeriod, HomeChart>> =
        _homePeriod.flatMapLatest { period -> chart(period).map { period to it } }

    val state: StateFlow<DashboardUiState> = combine(
        combine(env, transactions.observeFirstDate(), ::Pair),
        _excludedAccountIds,
        currentChart,
        recent,
        combine(upcoming, events.observeAll().map { list -> list.filter { it.isOpen } }.distinctUntilChanged(), ::Pair),
    ) { (env, firstDate), excluded, (period, chart), recent, (upcoming, openEvents) ->
        val active = accountIds(env)
        DashboardUiState(
            loading = false,
            hasAccounts = env.accounts.isNotEmpty(),
            today = env.today,
            firstDate = firstDate,
            display = env.display,
            homePeriod = period,
            chart = chart,
            accounts = env.activeAccounts(),
            accountLayout = env.layout,
            excludedAccountIds = AccountSelection.normalize(excluded, active),
            accountFilterIds = AccountSelection.toFilterIds(excluded, active),
            recent = recent,
            upcoming = upcoming,
            openEvents = openEvents,
        )
    }.stateIn(viewModelScope, TabSharing, DashboardUiState())

    /** The net wave of [period] for the selected accounts; each chart page observes its own. */
    fun chart(period: HomePeriod): SharedFlow<HomeChart> = synchronized(chartCache) {
        chartCache.getOrPut(period) {
            val job = SupervisorJob(viewModelScope.coroutineContext[Job])
            val flow = combine(
                env.map { it.today to it.zone }.distinctUntilChanged(),
                accountFilterIds,
            ) { day, accountIds -> day to accountIds }
                .flatMapLatest { (day, accountIds) ->
                    val (today, zone) = day
                    val (unit, buckets) = period.buckets(zone, today)
                    val filter = TransactionFilter(
                        from = buckets.first().from,
                        toExclusive = buckets.last().toExclusive,
                        accountIds = accountIds,
                    )
                    combine(
                        env,
                        analytics.observeByBucket(filter, Measure.INCOME, buckets).asRows(),
                        analytics.observeByBucket(filter, Measure.EXPENSE, buckets).asRows(),
                    ) { env, income, expense ->
                        buildChart(env, accountIds, period, today, unit, buckets, income, expense)
                    }
                }
                .distinctUntilChanged()
                .shareIn(CoroutineScope(viewModelScope.coroutineContext + job), TabSharing, replay = 1)
            CachedChart(job, flow)
        }.flow
    }

    private fun buildChart(
        env: AnalyticsEnv,
        accountIds: Set<Long>,
        period: HomePeriod,
        today: LocalDate,
        unit: BucketUnit,
        buckets: List<Bucket>,
        income: Rows,
        expense: Rows,
    ): HomeChart {
        val scope = resolveScope(accountIds, env.activeAccounts(), env.display)
        val converter = ScopeConverter(scope, env.table, env.now)
        fun cells(rows: Rows) = if (rows is Rows.Overflow) {
            buckets.map { ReportBuilder.OVERFLOW }
        } else {
            Reports.trend(buckets, rows.list(), converter).map { it.cell }
        }
        val incomeCells = cells(income)
        val expenseCells = cells(expense)
        val currency = scope.currency()
        val incomeTotal = incomeCells.sumCells().orZero(currency)
        val expenseTotal = expenseCells.sumCells().orZero(currency)
        val conversion = conversionInfo(incomeCells + expenseCells)
        return HomeChart(
            unit = unit,
            buckets = buckets,
            values = homeChartValues(period.mode, incomeCells, expenseCells, period.lastElapsedIndex(today)),
            net = netCashFlow(incomeTotal, expenseTotal),
            income = incomeTotal,
            expense = expenseTotal,
            currencyApprox = conversion.converted,
            conversion = conversion,
        )
    }

    private fun AnalyticsEnv.activeAccounts(): List<Account> =
        accounts.filter { it.account.status == AccountStatus.ACTIVE }.map { it.account }

    private fun accountIds(env: AnalyticsEnv): List<Long> = env.activeAccounts().map { it.id }

    private fun setHome(period: HomePeriod) {
        _homePeriod.value = period
        savedState[KEY_HOME_PERIOD] = period.toSaved()
    }

    fun setHomeMode(mode: HomeMode) {
        val current = _homePeriod.value
        if (current.mode != mode) setHome(current.withMode(mode, environment.today()))
    }

    /** Steps by the period's own length; never past today's month. */
    fun shiftHome(steps: Int) {
        val next = _homePeriod.value.shifted(steps)
        if (steps != 0 && !next.from.isAfter(YearMonth.from(environment.today()))) setHome(next)
    }

    /** A range-sheet confirm; confirming the range the sheet opened with keeps the period (see [confirmedRange]). */
    fun setHomeRange(from: YearMonth, to: YearMonth) {
        if (to.isBefore(from)) return
        val today = environment.today()
        val next = confirmedRange(_homePeriod.value, from, to, today).clampedTo(today)
        if (next != _homePeriod.value) setHome(next)
    }

    /** Jumps to [period] (a settled chart page); ignored when it starts after today's month. */
    fun showHomePeriod(period: HomePeriod) {
        if (period != _homePeriod.value && !period.from.isAfter(YearMonth.from(environment.today()))) setHome(period)
    }

    /** Accounts left out of Home; an account created later is shown. */
    fun setExcludedAccounts(excluded: Set<Long>) {
        _excludedAccountIds.value = excluded
    }

    /** What a fresh launch shows: the current days window. The initial period is built from this too. */
    private fun defaultPeriod(): HomePeriod = HomePeriod.current(HomeMode.DAYS, environment.today())

    override fun resetToDefault(): TabSnapshot? {
        val default = defaultPeriod().clampedTo(environment.today())
        val snapshot = DashboardSnapshot(_homePeriod.value, _excludedAccountIds.value)
        if (snapshot.period == default && snapshot.excludedAccountIds.isEmpty()) return null
        setHome(default)
        _excludedAccountIds.value = emptySet()
        return snapshot
    }

    override fun restore(snapshot: TabSnapshot) {
        if (snapshot !is DashboardSnapshot) return
        setHome(snapshot.period)
        _excludedAccountIds.value = snapshot.excludedAccountIds
    }
}
