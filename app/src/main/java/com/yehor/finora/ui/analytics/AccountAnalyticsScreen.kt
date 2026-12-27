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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.designsystem.chart.WaveChart
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.FinoraBadge
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.display.StatusBanner
import com.yehor.finora.designsystem.component.display.TintedBadge
import com.yehor.finora.designsystem.component.display.figureAir
import com.yehor.finora.designsystem.component.layout.FigureCard
import com.yehor.finora.designsystem.component.layout.PageScaffold
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.list.badgeContainer
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.component.sheet.rememberCurrencyName
import com.yehor.finora.designsystem.dots.FigureMotion
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.AmountHeroStyle
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountDetail
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.account.OpeningBalance
import com.yehor.finora.domain.analytics.AccountFigures
import com.yehor.finora.domain.analytics.BalancePoint
import com.yehor.finora.domain.analytics.BucketPlan
import com.yehor.finora.domain.analytics.BucketUnit
import com.yehor.finora.domain.analytics.CurrencyScope
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.NativeRow
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.analytics.PeriodState
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.ui.accounts.AccountBalanceAmount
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
        onOpenCategories = viewModel::openCategories,
        onEnterCategory = viewModel::enterCategory,
        onBackCategories = viewModel::backCategories,
        onCloseCategories = viewModel::closeCategories,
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
    onOpenCategories: (Measure) -> Unit,
    onEnterCategory: (Long) -> Unit,
    onBackCategories: (Int) -> Unit,
    onCloseCategories: () -> Unit,
) {
    val loaded = state as? AccountAnalyticsUiState.Loaded
    PageScaffold(
        topBar = {
            TopBar(loaded?.detail?.account?.name.orEmpty(), onBack)
        },
    ) { padding ->
        if (loaded == null) {
            Box(Modifier
                .fillMaxSize()
                .padding(padding))
            return@PageScaffold
        }
        val env = loaded.env
        val account = loaded.detail.account
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = FinoraSpacing.xl, end = FinoraSpacing.xl, top = FinoraSpacing.sm, bottom = shellBottomPadding + FinoraSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg),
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
                    AccountFlowList(loaded, figures, onShowAll, onOpenCategories)
                }
            }

            if (loaded.series.isNotEmpty()) {
                Column {
                    SectionHeader(stringResource(R.string.stats_account_balance_section))
                    FigureCard(atStart = true) { BalanceWave(loaded.series, loaded.seriesUnit) }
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
                        loaded.recent.forEach { item -> TransactionRow(item, onClick = { onOpenTransaction(item) }, accountIds = setOf(account.id)) }
                    }
                }
            }
        }
        loaded.sheet?.let { sheet ->
            AccountCategorySheet(
                loaded = loaded,
                sheet = sheet,
                onDismiss = onCloseCategories,
                onEnter = onEnterCategory,
                onBack = onBackCategories,
                onShowAll = onShowAll,
            )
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
    val currencyName = rememberCurrencyName()
    val subtitle = if (opening == null) {
        currencyName(currency)
    } else {
        stringResource(R.string.stats_account_opened, currency.code, formatDate(opening.occurredAt), opening.money.format())
    }
    val press = remember { MutableInteractionSource() }
    FigureCard(atStart = true) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        // A flow row: when the amount and the badge do not fit side by side, the badge wraps below
        // instead of being squeezed off screen.
        FlowRow(
            Modifier
                .heightIn(min = FinoraSize.touch)
                .figureAir()
                .pressScale(press)
                .clickable(
                    interactionSource = press,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.action_show_transactions),
                    onClick = { onShowAll(loaded.filter) },
                ),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (figures == null) {
                AccountBalanceAmount(loaded.detail.balance, MaterialTheme.typography.headlineLarge, figure = FigureSize.Hero)
            } else {
                val end = figures.balanceAtEnd
                // An amount wider than the whole row steps down a size rather than being clipped.
                MainFigure(
                    end.format(),
                    FigureSize.Hero,
                    AmountHeroStyle,
                    if (end.amountMinor < 0) finance.negative else scheme.onSurface,
                    motion = FigureMotion.Value,
                    smaller = MaterialTheme.typography.headlineLarge,
                )
                figures.netChange?.let { net ->
                    when {
                        net.amountMinor == 0L -> FinoraBadge("±0")
                        // Lending money is not income, and being repaid is not a loss.
                        loaded.detail.account.type == AccountType.DEBT -> FinoraBadge(signedMoney(net))
                        else -> TintedBadge(signedMoney(net), if (net.amountMinor > 0) finance.income else finance.negative)
                    }
                }
            }
        }
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
}

/**
 * "How it changed": the start balance, then each non-zero flow, in then out, so the card reads as a
 * sum. Income and Expenses carry their category split and open the category sheet; the other rows
 * open the filtered list. No end row: the hero shows the end balance.
 */
@Composable
private fun AccountFlowList(
    loaded: AccountAnalyticsUiState.Loaded,
    figures: AccountFigures,
    onShowAll: (TransactionFilter) -> Unit,
    onOpenCategories: (Measure) -> Unit,
) {
    val rows = accountFlowRows(figures)
    GroupedCard(Modifier.fillMaxWidth()) {
        rows.forEachIndexed { index, row ->
            if (index > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            AccountFlowItem(row, loaded, onShowAll, onOpenCategories)
        }
    }
}

/** One flow row: `ListRow` + `RoundIcon` + amount; Income and Expenses add the split and legend as one tap target. */
@Composable
private fun AccountFlowItem(
    row: AccountFlowRow,
    loaded: AccountAnalyticsUiState.Loaded,
    onShowAll: (TransactionFilter) -> Unit,
    onOpenCategories: (Measure) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val finance = MaterialTheme.finance
    val locale = LocalConfiguration.current.locales[0]
    val env = loaded.env
    val neutral = scheme.surfaceContainerHighest
    val measure = row.flow.categoryMeasure
    val report = when (measure) {
        Measure.INCOME -> loaded.income
        Measure.EXPENSE -> loaded.expense
        else -> null
    }
    // Loans and repayments are not income or expenses, so their rows are plain.
    val isDebt = loaded.detail.account.type == AccountType.DEBT
    val icon: @Composable () -> Unit = {
        when (row.flow) {
            AccountFlow.START -> RoundIcon(AppIcons.Time, scheme.onSurfaceVariant, container = neutral)
            AccountFlow.INITIAL -> RoundIcon(AppIcons.Account, scheme.onSurfaceVariant, container = neutral)
            AccountFlow.INCOME -> RoundIcon(AppIcons.Income, finance.income)
            AccountFlow.EXPENSES -> RoundIcon(AppIcons.Expense, finance.expense)
            AccountFlow.PAID_FOR_OTHERS, AccountFlow.PAID_FOR_ACCOUNT ->
                RoundIcon(AppIcons.People, scheme.onSurfaceVariant, container = neutral)
            AccountFlow.TRANSFERS_IN -> TransferIcon(if (isDebt) scheme.onSurfaceVariant else finance.income)
            AccountFlow.TRANSFERS_OUT -> TransferIcon(if (isDebt) scheme.onSurfaceVariant else finance.expense)
        }
    }
    val title = when (row.flow) {
        AccountFlow.START -> stringResource(R.string.stats_account_balance_on, stepDateLabel(env.period.fromDate, env.today, locale))
        AccountFlow.INITIAL -> stringResource(R.string.stats_account_initial_balance)
        AccountFlow.INCOME -> stringResource(R.string.stats_account_income)
        AccountFlow.TRANSFERS_IN -> stringResource(R.string.stats_account_transfers_in)
        AccountFlow.EXPENSES -> stringResource(R.string.stats_account_expense)
        AccountFlow.TRANSFERS_OUT -> stringResource(R.string.stats_account_transfers_out)
        AccountFlow.PAID_FOR_OTHERS -> stringResource(R.string.paid_for_others)
        AccountFlow.PAID_FOR_ACCOUNT -> stringResource(R.string.paid_for_account, loaded.detail.account.name)
    }
    val subtitle = when {
        row.flow == AccountFlow.START -> stringResource(R.string.stats_account_period_start)
        row.count > 0 -> pluralStringResource(R.plurals.expenses_count, row.count, row.count)
        report != null -> report.total.operationCount.let { n -> pluralStringResource(R.plurals.analytics_operations, n, n) }
        else -> null
    }
    val amountColor = when (row.flow) {
        AccountFlow.START -> if (row.money.amountMinor < 0) finance.negative else scheme.onSurface
        // Paid for someone is a debt, neither spending nor income.
        AccountFlow.INITIAL, AccountFlow.PAID_FOR_OTHERS, AccountFlow.PAID_FOR_ACCOUNT -> scheme.onSurface
        AccountFlow.INCOME -> finance.income
        AccountFlow.EXPENSES -> finance.expense
        AccountFlow.TRANSFERS_IN -> if (isDebt) scheme.onSurface else finance.income
        AccountFlow.TRANSFERS_OUT -> if (isDebt) scheme.onSurface else finance.expense
    }
    val amount = if (row.flow == AccountFlow.START) row.money.format() else signedMoney(row.money)
    val trailing: @Composable () -> Unit = { AmountText(amount, AmountStyle, amountColor, animate = false) }

    if (measure != null && report != null) {
        val press = remember { MutableInteractionSource() }
        Column(
            Modifier
                .fillMaxWidth()
                .pressScale(press, PressScale.ROW)
                .clickable(
                    interactionSource = press,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.stats_account_show_categories),
                    onClick = { onOpenCategories(measure) },
                )
                .semantics(mergeDescendants = true) {},
        ) {
            ListRow(icon = icon, title = title, subtitle = subtitle, trailing = trailing)
            CategorySplit(
                report = report,
                measure = measure,
                categories = env.categories,
                modifier = Modifier.padding(start = ListRowIconInset, end = FinoraSpacing.md, bottom = FinoraSpacing.md),
                legend = 3,
            )
        }
    } else {
        ListRow(
            icon = icon,
            title = title,
            subtitle = subtitle,
            trailing = trailing,
            onClick = { onShowAll(loaded.filter.copy(types = row.types)) },
            onClickLabel = stringResource(R.string.action_show_transactions),
            role = Role.Button,
        )
    }
}

/** A transfer flow: the transfer glyph in the flow's colour, lighter than the income / expense icon. */
@Composable
private fun TransferIcon(tint: Color) {
    RoundIcon(AppIcons.Transfer, tint.copy(alpha = FinoraAlpha.MUTED), container = badgeContainer(tint, FinoraAlpha.SOFT))
}

/**
 * The category drill-down of one measure for this account and period: the Statistics `CategoryCard`
 * under an "Expenses · November" header with the total. Opening a list closes the sheet first.
 */
@Composable
private fun AccountCategorySheet(
    loaded: AccountAnalyticsUiState.Loaded,
    sheet: CategorySheet,
    onDismiss: () -> Unit,
    onEnter: (Long) -> Unit,
    onBack: (Int) -> Unit,
    onShowAll: (TransactionFilter) -> Unit,
) {
    val finance = MaterialTheme.finance
    val env = loaded.env
    val income = sheet.measure == Measure.INCOME
    val measureName = stringResource(if (income) R.string.stats_account_income else R.string.stats_account_expense)
    val title = stringResource(R.string.stats_account_sheet_title, measureName, periodTitle(env.periodState, env.period))
    FinoraSheet(onDismiss) {
        SheetHeader(
            title = title,
            trailing = {
                AmountText(
                    cellText(sheet.report.total),
                    AmountStyle,
                    if (income) finance.income else finance.expense,
                    animate = false,
                )
            },
        )
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(top = FinoraSpacing.sm, bottom = FinoraSpacing.lg),
        ) {
            CategoryCard(
                report = sheet.report,
                measure = sheet.measure,
                base = loaded.filter,
                compare = false,
                categories = env.categories,
                onEnter = onEnter,
                onBack = onBack,
                onOpen = {
                    onDismiss()
                    onShowAll(it)
                },
                showTitle = false,
            )
        }
    }
}

/** Height of the small balance wave. */
private val BalanceWaveHeight = 72.dp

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
            .height(BalanceWaveHeight)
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

    private fun category(id: Long, name: String, icon: String, color: Long, type: CategoryType) =
        Category(id, name, icon, color, type, null, 0L)

    private val food = category(1, "Groceries", "shopping", 0xFFFF9F6EL, CategoryType.EXPENSE)
    private val dining = category(2, "Restaurants", "restaurant", 0xFFB18CFFL, CategoryType.EXPENSE)
    private val transport = category(3, "Transport", "bus", 0xFF78B4FFL, CategoryType.EXPENSE)
    private val home = category(4, "Home", "home", 0xFF6FD3B8L, CategoryType.EXPENSE)
    private val salary = category(100, "Salary", "salary", 0xFF7BD88FL, CategoryType.INCOME)
    private val freelance = category(101, "Freelance", "bonus", 0xFFFFD36EL, CategoryType.INCOME)
    private val categories = listOf(food, dining, transport, home, salary, freelance)

    private fun row(category: Category, minor: Long, count: Int) = NativeRow(category.id, money(minor), count)

    fun loaded(
        state: PeriodState,
        status: AccountStatus,
        opening: OpeningBalance?,
        figures: AccountFigures?,
        balance: Long,
        income: List<NativeRow> = emptyList(),
        expense: List<NativeRow> = emptyList(),
        sheet: Measure? = null,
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
            layout = AccountLayout(),
            categories = categories,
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
        val scope = CurrencyScope.Native(uah)
        val incomeReport = ReportBuilder.category(env, scope, Measure.INCOME, Rows.Ok(income), null, emptyList())
        val expenseReport = ReportBuilder.category(env, scope, Measure.EXPENSE, Rows.Ok(expense), null, emptyList())
        val open = sheet?.let { CategorySheet(it, if (it == Measure.INCOME) incomeReport else expenseReport) }
        return AccountAnalyticsUiState.Loaded(
            env, detail, figures, series, unit, emptyList(), filter, null, incomeReport, expenseReport, open,
        )
    }

    private fun normal(sheet: Measure?) = loaded(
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
        income = listOf(row(salary, 1_500_000, 1), row(freelance, 340_000, 2)),
        expense = listOf(
            row(food, 620_000, 12),
            row(dining, 385_945, 5),
            row(transport, 310_000, 6),
            row(home, 180_000, 1),
        ),
        sheet = sheet,
    )

    val normal = normal(sheet = null)

    /** The expenses sheet open at the top level. */
    val expenseSheet = normal(sheet = Measure.EXPENSE)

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
        income = listOf(row(salary, 120_000, 1)),
        expense = listOf(row(food, 20_000, 2)),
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
        income = listOf(row(salary, 1_844_055, 1)),
        expense = listOf(row(food, 400_000, 5), row(transport, 200_000, 3)),
    )

    /** Nothing moved in the period and the start is negative: the start row only, its amount red. */
    val nothingMoved = loaded(
        state = PeriodState.preset(PeriodKind.MONTH),
        status = AccountStatus.ACTIVE,
        opening = null,
        figures = AccountFigures(
            currency = uah,
            balanceAtStart = money(-50_000),
            balanceAtEnd = money(-50_000),
            income = money(0),
            expense = money(0),
            transfersIn = money(0),
            transfersOut = money(0),
            initialBalanceInPeriod = money(0),
        ),
        balance = -50_000,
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
        onOpenCategories = {},
        onEnterCategory = {},
        onBackCategories = {},
        onCloseCategories = {},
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
private fun AccountAnalyticsExpenseSheetPreview() = AccountAnalyticsPreview(dark = false, AccountSample.expenseSheet)

@Preview(showBackground = true, heightDp = 1000, backgroundColor = 0xFF121314)
@Composable
private fun AccountAnalyticsExpenseSheetDarkPreview() = AccountAnalyticsPreview(dark = true, AccountSample.expenseSheet)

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
private fun AccountAnalyticsNothingMovedPreview() = AccountAnalyticsPreview(dark = false, AccountSample.nothingMoved)

@Preview(showBackground = true, heightDp = 1000, backgroundColor = 0xFF121314)
@Composable
private fun AccountAnalyticsNothingMovedDarkPreview() = AccountAnalyticsPreview(dark = true, AccountSample.nothingMoved)

@Preview(showBackground = true, heightDp = 1000)
@Composable
private fun AccountAnalyticsUnavailablePreview() = AccountAnalyticsPreview(dark = false, AccountSample.unavailable)

@Preview(showBackground = true, heightDp = 1000, backgroundColor = 0xFF121314)
@Composable
private fun AccountAnalyticsUnavailableDarkPreview() = AccountAnalyticsPreview(dark = true, AccountSample.unavailable)

// endregion
