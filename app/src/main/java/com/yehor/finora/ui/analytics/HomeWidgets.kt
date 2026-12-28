package com.yehor.finora.ui.analytics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.QuickAction
import com.yehor.finora.designsystem.component.display.FigureMotion
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.LabelDot
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.input.CalendarLogic
import com.yehor.finora.designsystem.component.input.PickerPill
import com.yehor.finora.designsystem.component.input.PickerPillRoom
import com.yehor.finora.designsystem.component.input.SegmentedPill
import com.yehor.finora.designsystem.component.layout.EqualColumns
import com.yehor.finora.designsystem.component.layout.PairedControls
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.widget.ActionPill
import com.yehor.finora.designsystem.component.widget.FigureTile
import com.yehor.finora.designsystem.component.widget.SquareState
import com.yehor.finora.designsystem.component.widget.SwipeSquare
import com.yehor.finora.designsystem.component.widget.WidgetPage
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.component.widget.WidgetRow
import com.yehor.finora.designsystem.component.widget.rememberSquareState
import com.yehor.finora.designsystem.component.widget.widgetFigure
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.listItemMotion
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.nothing.widget.CategoryRing
import com.yehor.finora.designsystem.nothing.widget.SpendingDay
import com.yehor.finora.designsystem.nothing.widget.SpendingDots
import com.yehor.finora.designsystem.theme.AmountHeroStyle
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.lineHeight
import com.yehor.finora.designsystem.theme.mark
import com.yehor.finora.domain.analytics.Bucket
import com.yehor.finora.domain.analytics.BucketUnit
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.money.AmountDecimals
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.shownAmount
import com.yehor.finora.ui.common.AccountsSheet
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.accountsLabel
import com.yehor.finora.ui.navigation.shellBottomPadding
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.flow.SharedFlow

/** What the widgets remember while Home scrolls: the pages of both squares, and what they showed in front. */
@Stable
internal class HomeWidgetsState(val spending: SquareState, val categories: SquareState, val seen: SeenInFront)

@Composable
internal fun rememberHomeWidgets(): HomeWidgetsState {
    val spending = rememberSquareState()
    val categories = rememberSquareState()
    val seen = rememberSeenInFront()
    return remember(spending, categories, seen) { HomeWidgetsState(spending, categories, seen) }
}

/**
 * Home between its top bar and what comes next as a grid: the controls, the total, two widgets in a row, the chart, the
 * actions, and two more widgets. The other look has the same as rows, from "period" to "quick" in `DashboardContent`.
 */
internal fun LazyListScope.homeWidgets(
    state: DashboardUiState,
    period: HomePeriod,
    today: LocalDate,
    widgets: HomeWidgetsState,
    guide: @Composable () -> Unit,
    payments: (@Composable () -> Unit)?,
    reduceMotion: Boolean,
    actions: DashboardActions,
    chartFor: (HomePeriod) -> SharedFlow<HomeChart>,
    onMode: (HomeMode) -> Unit,
    onShow: (HomePeriod) -> Unit,
    onRange: (YearMonth, YearMonth) -> Unit,
    onAccountsChange: (Set<Long>) -> Unit,
    onOpenTransactions: () -> Unit,
) {
    item(key = "period") {
        guide()
        ModeAndAccounts(state, period, onMode, onAccountsChange)
    }
    item(key = "hero") {
        TotalCard(period, today, state.firstDate, widgets.seen.value("total" to period, state.chart), onRange, onOpenTransactions)
    }
    item(key = "spending") {
        val chart = widgets.seen.value("total" to period, state.chart)
        val figures = widgets.seen.value("figures" to period, state.figures)
        WidgetRow(start = { SpendingSquare(period, figures, widgets.spending) }, end = { MoneyTiles(chart) })
    }
    item(key = "chart") { HomeChartPager(period, today, state.display, chartFor, onShow, readout = true, seen = widgets.seen) }
    item(key = "quick") {
        // The note is about every amount above, and under the actions it leaves them clear of the bar.
        Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
            ActionsCard(state.canTransfer, actions)
            // In line with the text on the cards.
            HomeConversionNote(state, inset = FinoraSpacing.lg)
        }
    }
    if (payments != null) item(key = "payments") { Box(listItemMotion(reduceMotion)) { payments() } }
    item(key = "figures") {
        val figures = widgets.seen.value("figures" to period, state.figures)
        WidgetRow(start = { SpendingTiles(period, figures) }, end = { CategorySquare(figures, widgets.categories) })
    }
}

/** The widgets without those that need more than a month's [chart], for `HomePicture`. */
@Composable
internal fun HomeWidgetsPicture(
    period: HomePeriod,
    today: LocalDate,
    chart: HomeChart,
    actions: DashboardActions,
    result: Modifier,
    marks: ActionMarks,
    graph: @Composable () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(WidgetGap)) {
    Column(result, verticalArrangement = Arrangement.spacedBy(WidgetGap)) {
        TotalCard(period, today, earliest = null, chart, onRange = { _, _ -> }, onOpenTransactions = {})
        WidgetRow(start = { Tiles { IncomeTile(chart) } }, end = { Tiles { ExpenseTile(chart) } })
        graph()
    }
    ActionsCard(canTransfer = true, actions, marks)
}

// ---- No accounts yet ----

/**
 * Home before the first account: in the middle that there is nothing yet, and at the bottom, where a thumb is, the two ways to
 * begin. It scrolls when large text needs more than the screen. [guide] is a line under the words.
 */
@Composable
internal fun NoAccountsPage(onAddAccount: () -> Unit, onRestore: () -> Unit, guide: @Composable () -> Unit, modifier: Modifier = Modifier) =
    BoxWithConstraints(modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(bottom = shellBottomPadding + FinoraSpacing.lg),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            HomeTopBar()
            NoAccountsWords(guide)
            Column(verticalArrangement = Arrangement.spacedBy(WidgetGap)) {
                ActionPill(AppIcons.Add, stringResource(R.string.dashboard_first_account_action), onAddAccount)
                ActionPill(AppIcons.Archive, stringResource(R.string.data_restore_title), onRestore, primary = false)
            }
        }
    }

@Composable
private fun NoAccountsWords(guide: @Composable () -> Unit) = Column(
    Modifier.fillMaxWidth().padding(vertical = FinoraSpacing.xxl),
    Arrangement.spacedBy(FinoraSpacing.sm),
    Alignment.CenterHorizontally,
) {
    val scheme = MaterialTheme.colorScheme
    // As many accounts as there are; the title says it to a screen reader.
    Box(Modifier.clearAndSetSemantics {}.padding(bottom = FinoraSpacing.sm)) { MainFigure("0", FigureSize.Hero, AmountHeroStyle, scheme.onSurface) }
    Text(
        stringResource(R.string.accounts_empty_title),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        color = scheme.onSurface,
        textAlign = TextAlign.Center,
    )
    Text(
        stringResource(R.string.dashboard_first_account_title),
        style = MaterialTheme.typography.bodyMedium,
        color = scheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    guide()
}

// ---- Controls ----

/** Days or Months, and beside it whose money is counted when there are several accounts. */
@Composable
private fun ModeAndAccounts(state: DashboardUiState, period: HomePeriod, onMode: (HomeMode) -> Unit, onAccountsChange: (Set<Long>) -> Unit) {
    @Composable
    fun Mode() = SegmentedPill(
        options = listOf(stringResource(R.string.home_days), stringResource(R.string.home_months)),
        selected = period.mode.ordinal,
        onSelect = { onMode(HomeMode.entries[it]) },
    )
    if (state.accounts.size <= 1) {
        Mode()
        return
    }
    var choosing by rememberSaveable { mutableStateOf(false) }
    PairedControls(
        // Not the name that is shown: the controls stay where they are whatever is chosen.
        secondLabel = stringResource(R.string.filter_all_accounts_selected),
        beside = PickerPillRoom,
        gap = WidgetGap,
        first = { Mode() },
        second = {
            PickerPill(accountsLabel(state.accounts, state.excludedAccountIds), { choosing = true }, active = state.excludedAccountIds.isNotEmpty())
        },
    )
    if (choosing) {
        AccountsSheet(state.accounts, state.accountLayout, state.excludedAccountIds, onAccountsChange, onDismiss = { choosing = false })
    }
}

// ---- Total ----

/** What the period came to, in the largest dots; a tap opens its operations. The period is chosen at the top right. */
@Composable
private fun TotalCard(
    period: HomePeriod,
    today: LocalDate,
    earliest: LocalDate?,
    chart: HomeChart?,
    onRange: (YearMonth, YearMonth) -> Unit,
    onOpenTransactions: () -> Unit,
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val net = chart?.net?.shown()
    GroupedCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(R.string.home_open_transactions), role = Role.Button, onClick = onOpenTransactions)
                // Nothing above: in the 48dp of the period the title already stands as far from the edge as in other widgets.
                .padding(bottom = FinoraSpacing.md),
        ) {
            Row(Modifier.padding(start = FinoraSpacing.lg, end = FinoraSpacing.xs), Arrangement.spacedBy(FinoraSpacing.sm), Alignment.CenterVertically) {
                val finance = MaterialTheme.finance
                LabelDot(if (net == null) scheme.onSurfaceVariant else if (net.amountMinor < 0) finance.negative else finance.income)
                Overline(stringResource(R.string.home_total), heading = true)
                PeriodPicker(homeChipLabel(period), onClick = { choosing = true }, Modifier.weight(1f))
            }
            // As high without the figure, so that nothing under it moves when it comes.
            Box(Modifier.padding(horizontal = FinoraSpacing.lg).heightIn(min = lineHeight(AmountHeroStyle)), contentAlignment = Alignment.CenterStart) {
                MainFigure(
                    if (net == null) stringResource(R.string.analytics_none) else heroNumber(net, chart.currencyApprox),
                    FigureSize.Hero,
                    AmountHeroStyle,
                    if (net == null) scheme.onSurfaceVariant else scheme.onSurface,
                    Modifier.shrinkToFit(),
                    symbol = net?.currency?.symbol,
                    motion = FigureMotion.Value,
                )
            }
        }
    }
    if (choosing) HomeRangeSheet(period, today, earliest, onRange, onDismiss = { choosing = false })
}

/** The chosen period with an arrow, at the end of its row. */
@Composable
private fun PeriodPicker(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val touch = remember { MutableInteractionSource() }
    Row(modifier, Arrangement.End) {
        Row(
            Modifier
                .pressScale(touch)
                .clip(FinoraShape.xl)
                .clickable(touch, ripple(), onClickLabel = stringResource(R.string.range_title), role = Role.Button, onClick = onClick)
                .heightIn(min = FinoraSize.touch)
                .padding(horizontal = FinoraSpacing.sm),
            Arrangement.spacedBy(FinoraSpacing.xs),
            Alignment.CenterVertically,
        ) {
            Text(
                label,
                Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(AppIcons.Dropdown, contentDescription = null, Modifier.size(IconSize.Medium), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---- Spending, income and expense ----

/** The days of a month or the months of a longer time as dots; on its second page what one of them costs. */
@Composable
private fun SpendingSquare(period: HomePeriod, figures: HomeFigures?, state: SquareState) {
    val locale = LocalConfiguration.current.locales[0]
    val byDay = figures?.let { it.unit == BucketUnit.DAY } ?: (period.monthCount == 1)
    SwipeSquare(pages = 2, state) { page ->
        if (page == 0) {
            val title = stringResource(if (byDay) R.string.home_spending_by_day else R.string.home_spending_by_month)
            val peak = figures?.peak?.let { peakText(figures, it, byDay, locale) }
            val none = noSpendingText(figures)
            WidgetPage(
                title,
                note = {
                    Row(Modifier.widgetFigure(), Arrangement.spacedBy(FinoraSpacing.sm), Alignment.CenterVertically) {
                        if (peak != null) LabelDot(MaterialTheme.mark)
                        Text(peak?.let { "${it.date} ${it.amount}" } ?: none, maxLines = 1)
                    }
                },
            ) {
                SpendingDots(
                    days = figures?.days(byDay, locale).orEmpty(),
                    offset = figures?.buckets?.firstOrNull()?.takeIf { byDay }?.let { weekday(it, locale) } ?: 0,
                    week = if (byDay) CalendarLogic.weekdayLetters(locale) else emptyList(),
                    red = figures?.peak,
                    description = peak?.let { stringResource(R.string.home_most_spent, it.date, it.amount) } ?: none,
                )
            }
        } else {
            WidgetPage(
                stringResource(if (byDay) R.string.home_average_day else R.string.home_average_month),
                note = { Text(homeChipLabel(period), Modifier.widgetFigure(), maxLines = 1) },
            ) {
                val average = figures?.average
                WidgetFigure(
                    average?.let { wholeUnits(it.amountMinor, it.currency, figures.approx, symbol = false) } ?: stringResource(R.string.analytics_none),
                    FigureSize.Hero,
                    symbol = average?.currency?.symbol,
                )
            }
        }
    }
}

private class PeakText(val date: String, val amount: String)

private fun peakText(figures: HomeFigures, index: Int, byDay: Boolean, locale: Locale): PeakText? {
    val bucket = figures.buckets.getOrNull(index) ?: return null
    val spent = figures.spent.getOrNull(index) ?: return null
    val date = if (byDay) bucket.fromDate.format(DateTimeFormatter.ofPattern("d MMM", locale)) else monthYearName(bucket.fromDate, locale)
    return PeakText(date, wholeUnits(spent, figures.currency, figures.approx))
}

/** What stands in place of the largest spending: that there is none yet, a dash when that is not known, nothing while it loads. */
@Composable
private fun noSpendingText(figures: HomeFigures?): String = when {
    figures == null -> ""
    figures.quiet == null -> stringResource(R.string.analytics_none)
    else -> stringResource(R.string.home_no_spending)
}

private fun HomeFigures.days(byDay: Boolean, locale: Locale): List<SpendingDay> = buckets.mapIndexed { index, bucket ->
    SpendingDay(spent.getOrNull(index), if (byDay) "" else CalendarLogic.capitalized(bucket.fromDate.month.getDisplayName(TextStyle.NARROW_STANDALONE, locale), locale))
}

/** How many days of its week come before the first day of a month. */
private fun weekday(first: Bucket, locale: Locale): Int =
    Math.floorMod(first.fromDate.dayOfWeek.value - CalendarLogic.firstDayOfWeek(locale).value, CalendarLogic.weekdayLetters(locale).size)

@Composable
private fun MoneyTiles(chart: HomeChart?) = Tiles {
    IncomeTile(chart)
    ExpenseTile(chart)
}

@Composable
private fun ColumnScope.IncomeTile(chart: HomeChart?) =
    MoneyTile(stringResource(R.string.transaction_kind_income), chart?.income, chart, MaterialTheme.finance.income)

@Composable
private fun ColumnScope.ExpenseTile(chart: HomeChart?) =
    MoneyTile(stringResource(R.string.transaction_kind_expense), chart?.expense, chart, MaterialTheme.finance.negative)

/** An amount without its currency, which stands beside the total; a screen reader says it. */
@Composable
private fun ColumnScope.MoneyTile(label: String, cell: Cell?, chart: HomeChart?, dot: Color) {
    val amount = cell?.shown()
    WidgetTile(
        label,
        amount?.let { shownAmount(it.amountMinor, it.currency, converted = chart?.currencyApprox == true, symbol = false) } ?: stringResource(R.string.analytics_none),
        dot = dot,
        spoken = "$label, ${cellText(cell)}",
    )
}

// ---- Quick actions ----

/** The four actions on one card. Only Expense has a circle, so they are not taken for a part of the bar below. */
@Composable
private fun ActionsCard(canTransfer: Boolean, actions: DashboardActions, marks: ActionMarks = ActionMarks()) = GroupedCard(Modifier.fillMaxWidth()) {
    EqualColumns(spacing = FinoraSpacing.xs, Modifier.padding(FinoraSpacing.xs)) {
        QuickAction(stringResource(R.string.transaction_kind_expense), AppIcons.Expense, actions.onAddTransaction, marks.expense, primary = true, onCard = true)
        QuickAction(stringResource(R.string.transaction_kind_income), AppIcons.Income, actions.onAddIncome, onCard = true)
        QuickAction(stringResource(R.string.transaction_kind_transfer), AppIcons.Transfer, actions.onAddTransfer, marks.transfer, enabled = canTransfer, onCard = true)
        QuickAction(stringResource(R.string.quick_recurring), AppIcons.Recurring, actions.onOpenRecurring, onCard = true)
    }
}

// ---- Change, days without spending, categories ----

@Composable
private fun SpendingTiles(period: HomePeriod, figures: HomeFigures?) = Tiles {
    val versus = stringResource(if (period.monthCount == 1) R.string.home_vs_month else R.string.home_vs_period)
    WidgetTile(versus, changeText(figures?.change), spoken = stringResource(R.string.home_change_spoken, versus, spokenChange(figures?.change)))
    val months = figures?.unit == BucketUnit.MONTH
    WidgetTile(
        stringResource(if (months) R.string.home_quiet_months else R.string.home_quiet_days),
        figures?.quiet?.toString() ?: stringResource(R.string.analytics_none),
    )
}

/** "+12%", "−8%" or "0%"; a dash when there is nothing to compare with. */
internal fun changeText(percent: Int?): String = when {
    percent == null -> "—"
    percent > 0 -> "+$percent%"
    percent < 0 -> "−${abs(percent.toLong())}%"
    else -> "0%"
}

@Composable
private fun spokenChange(percent: Int?): String = when {
    percent == null -> stringResource(R.string.home_change_unknown)
    percent > 0 -> stringResource(R.string.home_change_more, percent)
    percent < 0 -> stringResource(R.string.home_change_less, -percent)
    else -> stringResource(R.string.home_change_same)
}

/** The largest categories, a page for each: its share as a ring and a number, and what it cost. */
@Composable
private fun CategorySquare(figures: HomeFigures?, state: SquareState) {
    val top = figures?.top.orEmpty()
    SwipeSquare(pages = top.size.coerceAtLeast(1), state) { page ->
        val category = top.getOrNull(page)
        if (category == null) {
            // Spending without a category has no page of its own.
            WidgetPage(
                stringResource(if (figures?.peak != null) R.string.picker_uncategorized else R.string.categories_title),
                note = if (figures?.peak != null) null else { { Text(noSpendingText(figures), Modifier.widgetFigure(), maxLines = 1) } },
            ) {}
        } else {
            WidgetPage(
                category.name,
                name = true,
                note = { Text(wholeUnits(category.amount.amountMinor, category.amount.currency, figures?.approx == true), Modifier.widgetFigure(), maxLines = 1) },
            ) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(FinoraSpacing.sm, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                    CategoryRing(category.percent, MaterialTheme.finance.accent(ColorPalette.resolve(category.color, ColorPalette.defaultFor(category.type))))
                    Row(Modifier.weight(1f), Arrangement.End) { WidgetFigure("${category.percent}%", FigureSize.Pair) }
                }
            }
        }
    }
}

// ---- Shared ----

/** Two tiles one above the other, together as high as the square beside them. */
@Composable
private fun Tiles(content: @Composable ColumnScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(WidgetGap), content = content)

@Composable
private fun ColumnScope.WidgetTile(label: String, figure: String, dot: Color? = null, spoken: String? = null) =
    FigureTile(label, Modifier.fillMaxWidth().weight(1f), dot, spoken) { WidgetFigure(figure, FigureSize.Pair) }

@Composable
private fun WidgetFigure(text: String, size: FigureSize, symbol: String? = null) =
    MainFigure(text, size, AmountStyle, MaterialTheme.colorScheme.onSurface, Modifier.widgetFigure(), symbol = symbol)

/** The amount when all of it is known; what is left without a part of it would be taken for the whole. */
private fun Cell.shown(): Estimate? = estimate?.takeIf { !overflowed }

private fun wholeUnits(minor: Long, currency: Currency, converted: Boolean, symbol: Boolean = true): String =
    shownAmount(minor, currency, decimals = AmountDecimals.None, converted = converted, symbol = symbol)
