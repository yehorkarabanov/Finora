package com.yehor.finora.ui.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.QuickAction
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.layout.EqualColumns
import com.yehor.finora.designsystem.component.layout.PageScaffold
import com.yehor.finora.designsystem.component.layout.RoundTop
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.listItemMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.pageMargin
import com.yehor.finora.designsystem.theme.widgets
import com.yehor.finora.domain.analytics.UpcomingItem
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.ui.common.NoAccountsPage
import com.yehor.finora.ui.common.TransactionRow
import com.yehor.finora.ui.events.EventGroup
import com.yehor.finora.ui.navigation.shellBottomPadding
import com.yehor.finora.ui.recurring.RecurringListLogic
import com.yehor.finora.ui.recurring.RecurringScheduleBadge
import com.yehor.finora.ui.recurring.formatScheduleDate
import com.yehor.finora.ui.recurring.recurringSignedAmountColor
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** Where Home can send the user. */
data class DashboardActions(
    val onAddTransaction: () -> Unit,
    val onAddIncome: () -> Unit,
    val onAddTransfer: () -> Unit,
    val onAddAccount: () -> Unit,
    val onOpenTransactions: (TransactionFilter) -> Unit,
    val onOpenTransaction: (TransactionItem) -> Unit,
    val onOpenSchedule: (Long) -> Unit,
    val onOpenRecurring: () -> Unit,
    val onOpenPayments: () -> Unit = {},
    val onOpenEvents: () -> Unit = {},
    val onOpenEvent: (Long) -> Unit = {},
    /** To the backups, for whoever comes with a copy instead of beginning anew. */
    val onRestore: () -> Unit = {},
)

@Composable
fun DashboardScreen(
    actions: DashboardActions,
    viewModel: DashboardViewModel = hiltViewModel(),
    listState: LazyListState = rememberLazyListState(),
    guide: @Composable () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    DashboardContent(
        state = state,
        guide = guide,
        actions = actions,
        chartFor = viewModel::chart,
        onMode = viewModel::setHomeMode,
        onShow = viewModel::showHomePeriod,
        onRange = viewModel::setHomeRange,
        onAccountsChange = viewModel::setExcludedAccounts,
        listState = listState,
        figures = viewModel.figures,
        notices = rememberHomeNotices(onOpenPayments = actions.onOpenPayments),
    )
}

private val NoFigures = MutableStateFlow<HomeFigures?>(null)

@Composable
internal fun DashboardContent(
    state: DashboardUiState,
    /** Nora's place: a card above the period, or a line below the card about the first account. Often nothing. */
    guide: @Composable () -> Unit = {},
    actions: DashboardActions,
    chartFor: (HomePeriod) -> SharedFlow<HomeChart>,
    onMode: (HomeMode) -> Unit,
    onShow: (HomePeriod) -> Unit,
    onRange: (YearMonth, YearMonth) -> Unit,
    onAccountsChange: (Set<Long>) -> Unit,
    listState: LazyListState = rememberLazyListState(),
    /** Collected by the widgets only: nothing else shows them. */
    figures: StateFlow<HomeFigures?> = NoFigures,
    notices: HomeNotices = HomeNotices.None,
) {
    // Upcoming comes and goes with its schedules: it fades, and Recent below slides instead of jumping.
    val reduceMotion = rememberReduceMotion()
    val inWidgets = MaterialTheme.widgets
    val widgetsState = rememberHomeWidgets()
    val shownFigures = if (inWidgets) figures.collectAsStateWithLifecycle().value else null
    // Widgets stand closer to each other than to the groups after them.
    val beforeGroup = Modifier.padding(top = if (inWidgets) FinoraSpacing.xs else 0.dp)
    // No FAB on Home (quick actions instead); the list keeps its last row clear of the floating bar.
    PageScaffold { padding ->
        val period = state.homePeriod
        val today = state.today
        when {
            state.loading || period == null || today == null -> Unit
            !state.hasAccounts && inWidgets -> NoAccountsPage(
                stringResource(R.string.dashboard_first_account_title),
                actions.onAddAccount, actions.onRestore, Modifier.padding(padding).padding(horizontal = pageMargin),
                top = { HomeTopBar() }, below = guide,
            )
            !state.hasAccounts -> Column(
                Modifier
                    .padding(padding)
                    .padding(horizontal = pageMargin),
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg),
            ) {
                HomeTopBar()
                FirstAccountCard(actions.onAddAccount)
                guide()
            }
            else -> RoundTop(Modifier.fillMaxSize().padding(padding)) { LazyColumn(
                Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(start = pageMargin, end = pageMargin, bottom = shellBottomPadding + FinoraSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(if (inWidgets) WidgetGap else FinoraSpacing.md),
            ) {
                item(key = "top") { HomeTopBar() }
                notices.warning?.let { item(key = "warning") { Box(listItemMotion(reduceMotion)) { it() } } }
                fun openPeriod(type: OperationType? = null, category: Long? = null) {
                    periodFilter(state, type, category)?.let { actions.onOpenTransactions(it) }
                }
                if (inWidgets) {
                    homeWidgets(
                        state, shownFigures, period, today, widgetsState, guide, notices.payments, reduceMotion,
                        actions, chartFor, onMode, onShow, onRange, onAccountsChange, onOpen = ::openPeriod,
                    )
                } else {
                    item(key = "period") {
                        guide()
                        HomePeriodControls(
                            period = period,
                            today = today,
                            earliest = state.firstDate,
                            accounts = state.accounts,
                            accountLayout = state.accountLayout,
                            excludedAccountIds = state.excludedAccountIds,
                            onMode = onMode,
                            onRange = onRange,
                            onAccountsChange = onAccountsChange,
                        )
                    }
                    item(key = "hero") {
                        HomeHero(period, today, state.chart, onOpenTransactions = { openPeriod() })
                    }
                    item(key = "chart") { ChartWithNote(state, period, today, chartFor, onShow) }
                    item(key = "quick") { QuickActions(state.canTransfer, actions, Modifier.padding(vertical = FinoraSpacing.xs)) }
                    notices.payments?.let { item(key = "payments") { Box(listItemMotion(reduceMotion)) { it() } } }
                }
                if (state.openEvents.isNotEmpty()) {
                    item(key = "events") { Box(listItemMotion(reduceMotion).then(beforeGroup)) { EventsSection(state.openEvents, actions) } }
                }
                if (state.upcoming.hasActiveSchedules) {
                    item(key = "upcoming") { Box(listItemMotion(reduceMotion).then(beforeGroup)) { UpcomingSection(state.upcoming, actions) } }
                }
                item(key = "recent") { Box(listItemMotion(reduceMotion).then(beforeGroup)) { RecentSection(state.recent, state.accountFilterIds, actions) } }
            } }
        }
    }
}

/** Where the guide points at the quick actions. */
internal class ActionMarks(val expense: Modifier = Modifier, val transfer: Modifier = Modifier)

private val NoActions = DashboardActions({}, {}, {}, {}, {}, {}, {}, {})

/**
 * What Home begins with in this look, for the guide's drawn phone: the result of [month], the [graph] of it and the quick
 * actions. [result] marks the first two together.
 */
@Composable
internal fun HomePicture(period: HomePeriod, today: LocalDate, month: HomeChart, result: Modifier, marks: ActionMarks, graph: @Composable () -> Unit) {
    if (MaterialTheme.widgets) {
        HomeWidgetsPicture(period, today, month, NoActions, result, marks, graph)
    } else {
        Column(result) {
            HomeHero(period, today, month, onOpenTransactions = {})
            graph()
        }
        QuickActions(canTransfer = true, NoActions, marks = marks)
    }
}

/** The chart of [period] and, under it, how its amounts were converted. */
@Composable
private fun ChartWithNote(
    state: DashboardUiState,
    period: HomePeriod,
    today: LocalDate,
    chartFor: (HomePeriod) -> SharedFlow<HomeChart>,
    onShow: (HomePeriod) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
    HomeChartPager(period, today, state.display, chartFor, onShow)
    HomeConversionNote(state)
}

/** How the amounts of Home's period were converted, when they were. */
@Composable
internal fun HomeConversionNote(state: DashboardUiState, inset: Dp = FinoraSpacing.xs) {
    val chart = state.chart
    val display = state.display
    if (chart != null && display != null) {
        ConversionNote(
            chart.conversion,
            resolveScope(state.accountFilterIds, state.accounts, display),
            Modifier.padding(horizontal = inset),
        )
    }
}

/** The income and expense of Home's period for the accounts shown, or only those of a [type] and a [category]. */
private fun periodFilter(state: DashboardUiState, type: OperationType? = null, category: Long? = null): TransactionFilter? {
    val buckets = state.chart?.buckets?.takeIf { it.isNotEmpty() } ?: return null
    return TransactionFilter(
        types = if (type != null) setOf(type) else setOf(OperationType.INCOME, OperationType.EXPENSE),
        categoryIds = setOfNotNull(category),
        from = buckets.first().from,
        toExclusive = buckets.last().toExclusive,
        accountIds = state.accountFilterIds,
    )
}

// ---- Empty state ----

@Composable
private fun FirstAccountCard(onAdd: () -> Unit) {
    GroupedCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(FinoraSpacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
        ) {
            RoundIcon(AppIcons.Account, MaterialTheme.colorScheme.primary, size = FinoraSize.badgeXl)
            Text(
                stringResource(R.string.dashboard_first_account_title),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                stringResource(R.string.accounts_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PrimaryButton(stringResource(R.string.dashboard_first_account_action), onAdd)
        }
    }
}

// ---- Quick actions ----

@Composable
private fun QuickActions(canTransfer: Boolean, actions: DashboardActions, modifier: Modifier = Modifier, marks: ActionMarks = ActionMarks()) {
    EqualColumns(FinoraSpacing.xs, modifier.fillMaxWidth()) {
        QuickAction(
            stringResource(R.string.transaction_kind_expense),
            AppIcons.Expense,
            onClick = actions.onAddTransaction,
            modifier = marks.expense,
            primary = true,
        )
        QuickAction(
            stringResource(R.string.transaction_kind_income),
            AppIcons.Income,
            onClick = actions.onAddIncome,
        )
        QuickAction(
            stringResource(R.string.transaction_kind_transfer),
            AppIcons.Transfer,
            onClick = actions.onAddTransfer,
            modifier = marks.transfer,
            enabled = canTransfer,
        )
        QuickAction(
            stringResource(R.string.quick_recurring),
            AppIcons.Recurring,
            onClick = actions.onOpenRecurring,
        )
    }
}

// ---- Events ----

/** Events shown on Home; the others are behind "See all". */
private const val EVENTS_LIMIT = 3

/** Purchases that wait to be split stay in sight until they are. */
@Composable
private fun EventsSection(events: List<Event>, actions: DashboardActions) {
    Column {
        SectionHeader(
            stringResource(R.string.more_events),
            actionLabel = stringResource(R.string.dashboard_see_all),
            onAction = actions.onOpenEvents,
        )
        EventGroup(events.take(EVENTS_LIMIT), actions.onOpenEvent)
    }
}

// ---- Upcoming ----

@Composable
private fun UpcomingSection(upcoming: UpcomingState, actions: DashboardActions) {
    Column(Modifier.padding(top = FinoraSpacing.xs)) {
        SectionHeader(
            stringResource(R.string.dashboard_upcoming),
            actionLabel = stringResource(R.string.dashboard_see_all),
            onAction = actions.onOpenRecurring,
        )
        Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
            if (upcoming.attentionCount > 0 || upcoming.items.isNotEmpty()) {
                GroupedCard(Modifier.fillMaxWidth()) {
                    if (upcoming.attentionCount > 0) {
                        ListRow(
                            icon = { RoundIcon(AppIcons.Warning, MaterialTheme.colorScheme.error) },
                            title = pluralStringResource(R.plurals.dashboard_schedules_attention, upcoming.attentionCount, upcoming.attentionCount),
                            subtitle = null,
                            trailing = {},
                            onClick = actions.onOpenRecurring,
                        )
                    }
                    upcoming.items.forEach { item -> UpcomingRow(item, actions.onOpenSchedule) }
                }
            }
            if (upcoming.items.isEmpty()) EmptyCard(stringResource(R.string.dashboard_upcoming_none))
        }
    }
}

@Composable
private fun UpcomingRow(item: UpcomingItem, onOpen: (Long) -> Unit) {
    val schedule = item.schedule
    ListRow(
        icon = { RecurringScheduleBadge(schedule) },
        title = schedule.name,
        subtitle = "${formatScheduleDate(item.date)} · ${schedule.account.name}",
        trailing = {
            AmountText(
                RecurringListLogic.signedAmount(schedule.kind, schedule.money),
                AmountStyle,
                recurringSignedAmountColor(schedule.kind),
                animate = false,
            )
        },
        onClick = { onOpen(schedule.id) },
        titleWeight = FontWeight.SemiBold,
    )
}

// ---- Recent ----

@Composable
private fun RecentSection(recent: List<TransactionItem>, accountFilterIds: Set<Long>, actions: DashboardActions) {
    Column(Modifier.padding(top = FinoraSpacing.xs)) {
        SectionHeader(
            stringResource(R.string.dashboard_recent),
            actionLabel = if (recent.isEmpty()) null else stringResource(R.string.dashboard_see_all),
            onAction = { actions.onOpenTransactions(TransactionFilter(accountIds = accountFilterIds)) },
        )
        if (recent.isEmpty()) {
            EmptyCard(stringResource(R.string.dashboard_no_recent), icon = AppIcons.Receipt)
        } else {
            GroupedCard(Modifier.fillMaxWidth()) {
                recent.forEach { item ->
                    TransactionRow(
                        item,
                        onClick = { actions.onOpenTransaction(item) },
                        accountIds = accountFilterIds,
                    )
                }
            }
        }
    }
}


