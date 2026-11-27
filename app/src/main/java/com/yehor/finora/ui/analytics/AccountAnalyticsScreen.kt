package com.yehor.finora.ui.analytics

import com.yehor.finora.designsystem.component.display.StatusBanner
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.component.navigation.TopBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.domain.analytics.BucketUnit
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.ui.accounts.BalanceText
import com.yehor.finora.ui.accounts.formatDate
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.common.TransactionRow
import com.yehor.finora.designsystem.chart.BalanceLine
import java.time.format.DateTimeFormatter
import com.yehor.finora.ui.navigation.shellBottomPadding

@Composable
fun AccountAnalyticsScreen(
    onBack: () -> Unit,
    onOpenTransaction: (TransactionItem) -> Unit,
    onShowAll: (TransactionFilter) -> Unit,
    viewModel: AccountAnalyticsViewModel,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state) {
        if (state is AccountAnalyticsUiState.Missing) onBack()
    }
    AccountAnalyticsContent(state, viewModel, onBack, onOpenTransaction, onShowAll)
}

@Composable
private fun AccountAnalyticsContent(
    state: AccountAnalyticsUiState,
    vm: AccountAnalyticsViewModel,
    onBack: () -> Unit,
    onOpenTransaction: (TransactionItem) -> Unit,
    onShowAll: (TransactionFilter) -> Unit,
) {
    Scaffold(
        topBar = {
            TopBar(stringResource(R.string.stats_account_title), onBack)
        },
    ) { padding ->
        val loaded = state as? AccountAnalyticsUiState.Loaded
        if (loaded == null) {
            Box(Modifier.fillMaxSize().padding(padding))
            return@Scaffold
        }
        val env = loaded.env
        val account = loaded.detail.account
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = FinoraSpacing.screen, vertical = 12.dp)
                .padding(bottom = shellBottomPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (account.status == AccountStatus.ARCHIVED) {
                StatusBanner(stringResource(R.string.stats_account_archived))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(account.icon, account.color, ColorPalette.ACCOUNT_DEFAULT, size = 48)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(account.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        account.currency.code,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Column {
                Text(
                    stringResource(R.string.stats_account_current_balance),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BalanceText(loaded.detail.balance, large = true)
            }
            val opening = loaded.detail.openingBalance
            Column {
                SectionHeader(stringResource(R.string.stats_account_initial_balance))
                GroupedCard(Modifier.fillMaxWidth()) {
                    if (opening == null) {
                        FigureRow(stringResource(R.string.account_detail_no_initial_balance), null)
                    } else {
                        FigureRow(formatDate(opening.occurredAt), opening.money.format())
                    }
                }
            }

            PeriodSelector(
                state = env.periodState,
                period = env.period,
                onSelect = vm::selectPeriod,
                onCustom = vm::setCustomPeriod,
                modifier = Modifier.fillMaxWidth(),
                arrows = true,
                canShiftForward = env.canShiftForward,
                onShift = vm::shiftPeriod,
            )
            val figures = loaded.figures
            Column {
                SectionHeader(stringResource(R.string.filter_period))
                if (figures == null) {
                    EmptyCard(stringResource(R.string.valuation_unavailable))
                } else {
                    val finance = MaterialTheme.finance
                    val onSurface = MaterialTheme.colorScheme.onSurface
                    val rows = buildList {
                        add(Triple(stringResource(R.string.stats_account_balance_start), figures.balanceAtStart.format(), onSurface))
                        add(Triple(stringResource(R.string.stats_account_income), figures.income.format(), finance.income))
                        add(Triple(stringResource(R.string.stats_account_expense), figures.expense.format(), finance.expense))
                        add(Triple(stringResource(R.string.stats_account_transfers_in), figures.transfersIn.format(), onSurface))
                        add(Triple(stringResource(R.string.stats_account_transfers_out), figures.transfersOut.format(), onSurface))
                        if (figures.initialBalanceInPeriod.amountMinor != 0L) {
                            add(Triple(stringResource(R.string.stats_account_initial_balance), figures.initialBalanceInPeriod.format(), onSurface))
                        }
                        add(Triple(stringResource(R.string.stats_account_balance_end), figures.balanceAtEnd.format(), onSurface))
                        figures.netChange?.let {
                            val color = when {
                                it.amountMinor > 0 -> finance.income
                                it.amountMinor < 0 -> finance.negative
                                else -> onSurface
                            }
                            add(Triple(stringResource(R.string.stats_account_net), signedMoney(it), color))
                        }
                    }
                    GroupedCard(Modifier.fillMaxWidth()) {
                        rows.forEachIndexed { i, (label, value, color) ->
                            if (i > 0) FinoraDivider(start = 14.dp, end = 14.dp)
                            FigureRow(label, value, color)
                        }
                    }
                }
            }

            Column {
                SectionHeader(stringResource(R.string.stats_account_balance_over_time))
                if (loaded.series.isEmpty()) {
                    EmptyCard(stringResource(R.string.valuation_unavailable))
                } else {
                    BalanceSeriesSection(loaded)
                }
            }

            Column {
                SectionHeader(
                    stringResource(R.string.dashboard_recent),
                    actionLabel = if (loaded.recent.isEmpty()) null else stringResource(R.string.action_show_transactions),
                    onAction = { onShowAll(loaded.filter) },
                )
                if (loaded.recent.isEmpty()) {
                    EmptyCard(stringResource(R.string.stats_no_data))
                } else {
                    GroupedCard(Modifier.fillMaxWidth()) {
                        loaded.recent.forEach { item -> TransactionRow(item, onClick = { onOpenTransaction(item) }) }
                    }
                }
            }
        }
    }
}

@Composable
private fun BalanceSeriesSection(loaded: AccountAnalyticsUiState.Loaded) {
    val series = loaded.series
    val labels = series.map { pointLabel(it.bucket.fromDate, loaded.seriesUnit) }
    val values = series.map { it.balance.amountMinor }
    val description = series.indices.joinToString(". ") { "${labels[it]} ${series[it].balance.format()}" }
    BalanceLine(
        values = values,
        color = MaterialTheme.colorScheme.primary,
        description = description,
        modifier = Modifier.padding(bottom = 8.dp),
    )
    // The numbers behind the line, as text.
    GroupedCard(Modifier.fillMaxWidth()) {
        series.forEachIndexed { i, point ->
            if (i > 0) FinoraDivider(start = 14.dp, end = 14.dp)
            FigureRow(labels[i], point.balance.format())
        }
    }
}

/** A label with its value on the right; a null [value] leaves the right side empty. */
@Composable
private fun FigureRow(label: String, value: String?, color: Color = MaterialTheme.colorScheme.onSurface) {
    ListRow(
        icon = {},
        title = label,
        subtitle = null,
        trailing = {
            if (value != null) AmountText(value, style = AmountStyle, color = color, animate = false)
        },
    )
}

private fun pointLabel(date: java.time.LocalDate, unit: BucketUnit): String = when (unit) {
    BucketUnit.DAY -> date.format(DateTimeFormatter.ofPattern("d MMM"))
    BucketUnit.MONTH -> date.format(DateTimeFormatter.ofPattern("MMM yy"))
    BucketUnit.YEAR -> date.year.toString()
}
