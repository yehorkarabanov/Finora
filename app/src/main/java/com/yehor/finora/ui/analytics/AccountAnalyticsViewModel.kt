package com.yehor.finora.ui.analytics

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.AnalyticsRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.account.AccountDetail
import com.yehor.finora.domain.analytics.AccountFigures
import com.yehor.finora.domain.analytics.BalancePoint
import com.yehor.finora.domain.analytics.BucketPlan
import com.yehor.finora.domain.analytics.BucketUnit
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.money.MoneyOverflowException
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.ui.navigation.AccountAnalytics
import com.yehor.finora.ui.navigation.KeyedFactory
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate

private const val ACCOUNT_RECENT = 10

sealed interface AccountAnalyticsUiState {
    data object Loading : AccountAnalyticsUiState
    data object Missing : AccountAnalyticsUiState

    data class Loaded(
        val env: AnalyticsEnv,
        val detail: AccountDetail,
        /** Null when a sum did not fit in a Long (R13). */
        val figures: AccountFigures?,
        /** Empty when a running balance did not fit in a Long. */
        val series: List<BalancePoint>,
        val seriesUnit: BucketUnit,
        val recent: List<TransactionItem>,
        /** The account and the period, for "Show all". */
        val filter: TransactionFilter,
        /** The account's first entry, opening balance included; null when it has none. */
        val firstDate: LocalDate?,
        /** Income and expense by category, top level, for the flow rows. */
        val income: CategoryReport,
        val expense: CategoryReport,
        /** The category drill-down sheet; null while it is closed. */
        val sheet: CategorySheet?,
    ) : AccountAnalyticsUiState
}

/** The open category sheet: one measure's report at the drilled path. */
data class CategorySheet(val measure: Measure, val report: CategoryReport)

private class Core(
    val figures: AccountFigures?,
    val series: List<BalancePoint>,
    val recent: List<TransactionItem>,
    val firstDate: LocalDate?,
)

private data class SheetState(val measure: Measure, val path: List<Long> = emptyList())

/** Account statistics. Always native: nothing here is converted (PRD 12.6). Read-only (R1). */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = AccountAnalyticsViewModel.Factory::class)
class AccountAnalyticsViewModel @AssistedInject constructor(
    @Assisted route: AccountAnalytics,
    savedState: SavedStateHandle,
    private val environment: AnalyticsEnvironment,
    private val analytics: AnalyticsRepository,
    accounts: AccountRepository,
    private val transactions: TransactionRepository,
) : ViewModel() {

    @AssistedFactory interface Factory : KeyedFactory<AccountAnalytics, AccountAnalyticsViewModel>

    private val accountId: Long = route.accountId

    private val periodHolder = PeriodHolder(
        savedState,
        route.period?.let(PeriodStateCodec::decode),
        environment::today,
    )

    /** Not tied to the period: the open sheet and its path survive a period change. */
    private val sheetState = MutableStateFlow<SheetState?>(null)

    val state: StateFlow<AccountAnalyticsUiState> =
        combine(environment.observe(periodHolder.period), accounts.observe(accountId)) { env, detail -> env to detail }
            .flatMapLatest { (env, detail) ->
                if (detail == null) flowOf(AccountAnalyticsUiState.Missing) else loaded(env, detail)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountAnalyticsUiState.Loading)

    private fun loaded(env: AnalyticsEnv, detail: AccountDetail): Flow<AccountAnalyticsUiState> {
        val (unit, buckets) = BucketPlan.auto(env.period, env.zone)
        val filter = TransactionFilter(
            accountIds = setOf(accountId),
            from = env.period.from,
            toExclusive = env.period.toExclusive,
        )
        val figures: Flow<AccountFigures?> = analytics.observeAccountFigures(accountId, env.period)
            .catch { e -> if (e is MoneyOverflowException) emit(null) else throw e }
        val series: Flow<List<BalancePoint>> = analytics.observeBalanceSeries(accountId, buckets)
            .catch { e -> if (e is MoneyOverflowException) emit(emptyList()) else throw e }
        val scope = resolveScope(setOf(accountId), env.allAccounts, env.display)
        val incomeRows = analytics.observeByCategory(filter, Measure.INCOME).asRows()
        val expenseRows = analytics.observeByCategory(filter, Measure.EXPENSE).asRows()
        val core = combine(
            figures,
            series,
            transactions.observeRecent(filter, ACCOUNT_RECENT),
            transactions.observeAccountFirstDate(accountId),
        ) { f, s, recent, firstDate ->
            // A period that runs past today (this month, this year) has buckets that haven't started;
            // their balance is only a repeat of today's, so the list and the line stop at today.
            val elapsed = s.filter { !it.bucket.fromDate.isAfter(env.today) }
            Core(f, elapsed, recent, firstDate)
        }
        return combine(core, incomeRows, expenseRows, sheetState) { base, income, expense, sheet ->
            val sheetReport = sheet?.let {
                val rows = if (it.measure == Measure.INCOME) income else expense
                CategorySheet(it.measure, ReportBuilder.category(env, scope, it.measure, rows, null, it.path))
            }
            AccountAnalyticsUiState.Loaded(
                env, detail, base.figures, base.series, unit, base.recent, filter, base.firstDate,
                income = ReportBuilder.category(env, scope, Measure.INCOME, income, null, emptyList()),
                expense = ReportBuilder.category(env, scope, Measure.EXPENSE, expense, null, emptyList()),
                sheet = sheetReport,
            )
        }
    }

    fun openCategories(measure: Measure) {
        sheetState.value = SheetState(measure)
    }

    fun enterCategory(id: Long) = sheetState.update { it?.copy(path = it.path + id) }

    fun backCategories(depth: Int) = sheetState.update { it?.copy(path = it.path.take(depth.coerceAtLeast(0))) }

    fun closeCategories() {
        sheetState.value = null
    }

    fun selectPeriod(kind: PeriodKind) = periodHolder.select(kind)

    fun setCustomPeriod(start: LocalDate, end: LocalDate) = periodHolder.setCustom(start, end)

    fun shiftPeriod(steps: Int) = periodHolder.shift(steps)
}
