package com.yehor.finora.ui.analytics

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.designsystem.chart.WaterfallChart
import com.yehor.finora.designsystem.chart.WaterfallKind
import com.yehor.finora.designsystem.chart.WaterfallStep
import com.yehor.finora.designsystem.chart.WaveChart
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.display.FinoraBadge
import com.yehor.finora.designsystem.component.display.StatusBanner
import com.yehor.finora.designsystem.component.display.TintedBadge
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountDetail
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.account.OpeningBalance
import com.yehor.finora.domain.analytics.AccountFigures
import com.yehor.finora.domain.analytics.BalancePoint
import com.yehor.finora.domain.analytics.BucketPlan
import com.yehor.finora.domain.analytics.BucketUnit
import com.yehor.finora.domain.analytics.CurrencyScope
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.analytics.PeriodState
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.ui.accounts.BalanceText
import com.yehor.finora.ui.accounts.formatDate
import com.yehor.finora.ui.common.TransactionRow
import com.yehor.finora.ui.navigation.shellBottomPadding
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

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
    AccountAnalyticsContent(
        state = state,
        onBack = onBack,
        onOpenTransaction = onOpenTransaction,
        onShowAll = onShowAll,
        onSelectPeriod = viewModel::selectPeriod,
        onCustomPeriod = viewModel::setCustomPeriod,
        onShiftPeriod = viewModel::shiftPeriod,
    )
}

@Composable
private fun AccountAnalyticsContent(
    state: AccountAnalyticsUiState,
    onBack: () -> Unit,
    onOpenTransaction: (TransactionItem) -> Unit,
    onShowAll: (TransactionFilter) -> Unit,
    onSelectPeriod: (PeriodKind) -> Unit,
    onCustomPeriod: (LocalDate, LocalDate) -> Unit,
    onShiftPeriod: (Int) -> Unit,
) {
    val loaded = state as? AccountAnalyticsUiState.Loaded
    Scaffold(
        topBar = {
            TopBar(loaded?.detail?.account?.name.orEmpty(), onBack)
        },
    ) { padding ->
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
            PeriodSelector(
                state = env.periodState,
                period = env.period,
                onSelect = onSelectPeriod,
                onCustom = onCustomPeriod,
                earliest = loaded.firstDate,
                modifier = Modifier.fillMaxWidth(),
                arrows = true,
                canShiftForward = env.canShiftForward,
                onShift = onShiftPeriod,
            )
            AccountHero(loaded, onShowAll)

            val figures = loaded.figures
            Column {
                SectionHeader(stringResource(R.string.stats_account_how_changed))
                if (figures == null) {
                    EmptyCard(stringResource(R.string.valuation_unavailable))
                } else {
                    WaterfallChart(waterfallSteps(loaded, figures, onShowAll), Modifier.fillMaxWidth())
                }
            }

            if (loaded.series.isNotEmpty()) {
                Column {
                    SectionHeader(stringResource(R.string.stats_account_balance_section))
                    BalanceWave(loaded.series, loaded.seriesUnit)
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

/**
 * "Balance on 31 Oct" over the end balance and its net-change badge, then the currency and opening line.
 * The amount row opens the account + period list. Without figures it falls back to the current balance.
 */
@Composable
private fun AccountHero(loaded: AccountAnalyticsUiState.Loaded, onShowAll: (TransactionFilter) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val finance = MaterialTheme.finance
    val locale = LocalConfiguration.current.locales[0]
    val env = loaded.env
    val figures = loaded.figures
    val label = when (val hero = if (figures == null) HeroLabel.Now else heroLabel(env.period, env.today)) {
        HeroLabel.Now -> stringResource(R.string.stats_account_balance_now)
        is HeroLabel.On -> stringResource(R.string.stats_account_balance_on, stepDateLabel(hero.date, env.today, locale))
    }
    val currency = loaded.detail.account.currency
    val opening = loaded.detail.openingBalance
    val subtitle = if (opening == null) {
        stringResource(R.string.stats_account_no_initial, currency.code)
    } else {
        stringResource(R.string.stats_account_opened, currency.code, formatDate(opening.occurredAt), opening.money.format())
    }
    val press = remember { MutableInteractionSource() }
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        // A flow row: when the amount and the badge do not fit side by side, the badge wraps below
        // instead of being squeezed off screen.
        FlowRow(
            Modifier
                .heightIn(min = 48.dp)
                .pressScale(press)
                .clickable(
                    interactionSource = press,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.action_show_transactions),
                    onClick = { onShowAll(loaded.filter) },
                ),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (figures == null) {
                BalanceText(loaded.detail.balance, large = true)
            } else {
                val end = figures.balanceAtEnd
                val endText = end.format()
                // An amount wider than the whole row steps down a size rather than being clipped.
                var shrink by remember(endText) { mutableStateOf(false) }
                val heroStyle = HeroStyle
                AmountText(
                    endText,
                    style = if (shrink) heroStyle.copy(fontSize = heroStyle.fontSize * 0.75f, lineHeight = heroStyle.lineHeight * 0.75f) else heroStyle,
                    color = if (end.amountMinor < 0) finance.negative else scheme.onSurface,
                    onTextLayout = { if (it.hasVisualOverflow) shrink = true },
                )
                figures.netChange?.let { net ->
                    when {
                        net.amountMinor == 0L -> FinoraBadge("±0")
                        else -> TintedBadge(signedMoney(net), if (net.amountMinor > 0) finance.income else finance.negative)
                    }
                }
            }
        }
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
}

/** The spec §5 rows: dated totals at both ends, the flows between them, each opening its filtered list. */
@Composable
private fun waterfallSteps(
    loaded: AccountAnalyticsUiState.Loaded,
    figures: AccountFigures,
    onShowAll: (TransactionFilter) -> Unit,
): List<WaterfallStep> {
    val scheme = MaterialTheme.colorScheme
    val finance = MaterialTheme.finance
    val locale = LocalConfiguration.current.locales[0]
    val env = loaded.env
    val start = stepDateLabel(env.period.fromDate, env.today, locale)
    val end = stepDateLabel(env.period.toDateInclusive, env.today, locale)
    val initial = stringResource(R.string.stats_account_initial_balance)
    val income = stringResource(R.string.stats_account_income)
    val transfersIn = stringResource(R.string.stats_account_transfers_in)
    val expenses = stringResource(R.string.stats_account_expense)
    val transfersOut = stringResource(R.string.stats_account_transfers_out)
    return accountSteps(figures).map { step ->
        val (label, bar, amount) = when (step.flow) {
            AccountFlow.START -> Triple(start, scheme.surfaceContainerHighest, scheme.onSurface)
            AccountFlow.INITIAL -> Triple(initial, scheme.outline, scheme.onSurface)
            AccountFlow.INCOME -> Triple(income, finance.income, finance.income)
            AccountFlow.TRANSFERS_IN -> Triple(transfersIn, scheme.outline, scheme.onSurface)
            AccountFlow.EXPENSES -> Triple(expenses, finance.expense, finance.expense)
            AccountFlow.TRANSFERS_OUT -> Triple(transfersOut, scheme.outlineVariant, scheme.onSurface)
            AccountFlow.END -> Triple(end, scheme.primary, scheme.onSurface)
        }
        WaterfallStep(
            label = label,
            amount = if (step.kind == WaterfallKind.DELTA) signedMoney(step.money) else step.money.format(),
            value = step.money.amountMinor,
            kind = step.kind,
            barColor = bar,
            amountColor = amount,
            emphasized = step.flow == AccountFlow.END,
            onClick = { onShowAll(loaded.filter.copy(types = step.types)) },
        )
    }
}

/** A small read-only wave of the elapsed balances; each point speaks "21 Nov, 23 480.00 ₴". */
@Composable
private fun BalanceWave(series: List<BalancePoint>, unit: BucketUnit) {
    val summary = stringResource(
        R.string.stats_account_chart_summary,
        series.first().balance.format(),
        series.last().balance.format(),
    )
    WaveChart(
        values = series.map { it.balance.amountMinor },
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
            .semantics { contentDescription = summary },
        label = { i -> "${pointLabel(series[i].bucket.fromDate, unit)}, ${series[i].balance.format()}" },
        live = false,
    )
}

private fun pointLabel(date: LocalDate, unit: BucketUnit): String = when (unit) {
    BucketUnit.DAY -> date.format(DateTimeFormatter.ofPattern("d MMM"))
    BucketUnit.MONTH -> date.format(DateTimeFormatter.ofPattern("MMM yy"))
    BucketUnit.YEAR -> date.year.toString()
}

// region Previews

private object AccountSample {
    val uah = CurrencyRegistry.get("UAH")
    val today: LocalDate = LocalDate.of(2026, 11, 27)

    fun money(minor: Long) = Money(minor, uah)

    fun loaded(
        state: PeriodState,
        status: AccountStatus,
        opening: OpeningBalance?,
        figures: AccountFigures?,
        balance: Long,
    ): AccountAnalyticsUiState.Loaded {
        val zone = ZoneOffset.UTC
        val period = state.resolve(today, zone, DayOfWeek.MONDAY)
        val env = AnalyticsEnv(
            periodState = state,
            period = period,
            today = today,
            zone = zone,
            firstDayOfWeek = DayOfWeek.MONDAY,
            accounts = emptyList(),
            categories = emptyList(),
            tags = emptyList(),
            table = RateTable.EMPTY,
            display = uah,
            now = 0L,
        )
        val account = Account(1, "Monobank", uah, AccountType.BANK, "bank", 0xFF5C8AF0L, null, status, 0L)
        val detail = AccountDetail(account, Balance.Value(money(balance)), opening, null)
        val (unit, buckets) = BucketPlan.auto(period, zone)
        val elapsed = buckets.filter { !it.fromDate.isAfter(today) }
        val from = figures?.balanceAtStart?.amountMinor ?: balance
        val to = figures?.balanceAtEnd?.amountMinor ?: balance
        val series = elapsed.mapIndexed { i, b ->
            val t = if (elapsed.size == 1) 1.0 else i.toDouble() / (elapsed.size - 1)
            val wobble = (((i * 37L) % 11L) - 5L) * (kotlin.math.abs(to - from) / 40L)
            BalancePoint(b, money((from + (to - from) * t).toLong() + if (i == elapsed.lastIndex) 0L else wobble))
        }
        val filter = TransactionFilter(accountIds = setOf(1L), from = period.from, toExclusive = period.toExclusive)
        val none = ReportBuilder.category(env, CurrencyScope.Display(uah), Measure.EXPENSE, Rows.Ok(emptyList()), null, emptyList())
        return AccountAnalyticsUiState.Loaded(env, detail, figures, series, unit, emptyList(), filter, null, none, none, null)
    }

    val normal = loaded(
        state = PeriodState.preset(PeriodKind.MONTH),
        status = AccountStatus.ACTIVE,
        opening = OpeningBalance(1, money(500_000), 1_735_862_400_000L),
        figures = AccountFigures(
            currency = uah,
            balanceAtStart = money(2_187_000),
            balanceAtEnd = money(2_431_055),
            income = money(1_840_000),
            expense = money(1_495_945),
            transfersIn = money(200_000),
            transfersOut = money(300_000),
            initialBalanceInPeriod = money(0),
        ),
        balance = 2_431_055,
    )

    val archivedNegative = loaded(
        state = PeriodState.custom(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)),
        status = AccountStatus.ARCHIVED,
        opening = null,
        figures = AccountFigures(
            currency = uah,
            balanceAtStart = money(-50_000),
            balanceAtEnd = money(30_000),
            income = money(120_000),
            expense = money(20_000),
            transfersIn = money(0),
            transfersOut = money(20_000),
            initialBalanceInPeriod = money(0),
        ),
        balance = 30_000,
    )

    /** A long negative end balance with a positive net change: the badge has to wrap on a 360dp phone. */
    val largeNegative = loaded(
        state = PeriodState.preset(PeriodKind.MONTH),
        status = AccountStatus.ACTIVE,
        opening = OpeningBalance(1, money(500_000), 1_735_862_400_000L),
        figures = AccountFigures(
            currency = uah,
            balanceAtStart = money(-25_554_110),
            balanceAtEnd = money(-24_310_055),
            income = money(1_844_055),
            expense = money(600_000),
            transfersIn = money(0),
            transfersOut = money(0),
            initialBalanceInPeriod = money(0),
        ),
        balance = -24_310_055,
    )

    val unavailable = loaded(
        state = PeriodState.preset(PeriodKind.MONTH),
        status = AccountStatus.ACTIVE,
        opening = OpeningBalance(1, money(500_000), 1_735_862_400_000L),
        figures = null,
        balance = 2_431_055,
    )
}

@Composable
private fun AccountAnalyticsPreview(dark: Boolean, state: AccountAnalyticsUiState) = PreviewTheme(dark) {
    AccountAnalyticsContent(
        state = state,
        onBack = {},
        onOpenTransaction = {},
        onShowAll = {},
        onSelectPeriod = {},
        onCustomPeriod = { _, _ -> },
        onShiftPeriod = {},
    )
}

@Preview(showBackground = true, heightDp = 1000)
@Composable
private fun AccountAnalyticsNormalPreview() = AccountAnalyticsPreview(dark = false, AccountSample.normal)

@Preview(showBackground = true, heightDp = 1000, backgroundColor = 0xFF121314)
@Composable
private fun AccountAnalyticsNormalDarkPreview() = AccountAnalyticsPreview(dark = true, AccountSample.normal)

@Preview(showBackground = true, heightDp = 1000)
@Composable
private fun AccountAnalyticsArchivedPreview() = AccountAnalyticsPreview(dark = false, AccountSample.archivedNegative)

@Preview(showBackground = true, heightDp = 1000, backgroundColor = 0xFF121314)
@Composable
private fun AccountAnalyticsArchivedDarkPreview() = AccountAnalyticsPreview(dark = true, AccountSample.archivedNegative)

@Preview(showBackground = true, widthDp = 360, heightDp = 1000)
@Composable
private fun AccountAnalyticsLargeNegativePreview() = AccountAnalyticsPreview(dark = false, AccountSample.largeNegative)

@Preview(showBackground = true, widthDp = 360, heightDp = 1000, backgroundColor = 0xFF121314)
@Composable
private fun AccountAnalyticsLargeNegativeDarkPreview() = AccountAnalyticsPreview(dark = true, AccountSample.largeNegative)

@Preview(showBackground = true, heightDp = 1000)
@Composable
private fun AccountAnalyticsUnavailablePreview() = AccountAnalyticsPreview(dark = false, AccountSample.unavailable)

@Preview(showBackground = true, heightDp = 1000, backgroundColor = 0xFF121314)
@Composable
private fun AccountAnalyticsUnavailableDarkPreview() = AccountAnalyticsPreview(dark = true, AccountSample.unavailable)

// endregion
