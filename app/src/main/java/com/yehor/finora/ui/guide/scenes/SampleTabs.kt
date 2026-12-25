package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.chart.WaveChart
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.navigation.SpeedDialItem
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.ui.analytics.CategoryLine
import com.yehor.finora.ui.analytics.CategoryReport
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.analytics.DrillRow
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.Share
import com.yehor.finora.domain.analytics.TopSplit
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.EstimateBasis
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.ui.accounts.AccountRow
import com.yehor.finora.ui.accounts.AccountTrend
import com.yehor.finora.ui.accounts.AccountsTotalHeader
import com.yehor.finora.ui.accounts.AccountsUiState
import com.yehor.finora.ui.accounts.DebtTotals
import com.yehor.finora.ui.accounts.DebtTotalsText
import com.yehor.finora.ui.accounts.TypeTotal
import com.yehor.finora.ui.accounts.ValuationCardState
import com.yehor.finora.ui.accounts.accountShares
import com.yehor.finora.ui.analytics.CategoryCard
import com.yehor.finora.ui.analytics.StatsTab
import com.yehor.finora.ui.analytics.StatsTabs
import com.yehor.finora.ui.common.TransactionRow
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.navigation.Tab

/*
 * The other three tabs of the drawn phone (Home is in SampleHome.kt), for every chapter that passes through them.
 */

/** Anchors of [HistoryTab]. */
internal const val HISTORY_SEARCH_ANCHOR = "history:search"
internal const val HISTORY_FILTERS_ANCHOR = "history:filters"

/** The search and the filters together. */
internal const val HISTORY_TOP_ANCHOR = "history:top"

/** The first entry of today's group. */
internal const val HISTORY_FIRST_ANCHOR = "history:first"

/** Anchors of [AccountsTab]. */
internal const val ACCOUNTS_TOTAL_ANCHOR = "accounts:total"
internal const val ACCOUNTS_OWN_ANCHOR = "accounts:own"
internal const val ACCOUNTS_DEBTS_ANCHOR = "accounts:debts"

/** What [StatisticsTab] can show: expenses, income, tags, accounts. */
internal const val STATS_TABS_ANCHOR = "stats:tabs"

/** The chart on the drawn Stats tab. */
private val StatsChartHeight = 110.dp

/** History: the search with [query] typed in, the filter pills and [today]'s entries, older ones below. */
@Composable
internal fun GuideScene.HistoryTab(
    today: List<TransactionItem>,
    yesterday: List<TransactionItem> = emptyList(),
    query: String = "",
    /** The label of the pill that is on, if one is. */
    activeFilter: String? = null,
    dialOpen: Boolean = false,
) {
    TabScreen(
        Tab.TRANSACTIONS,
        actions = {
            RoundIconButton(AppIcons.Sort, null, {})
            RoundIconButton(AppIcons.More, null, {})
        },
        fab = stringResource(R.string.transactions_add),
        dial = listOf(
            SpeedDialItem(stringResource(R.string.transaction_kind_transfer), AppIcons.Transfer) {},
            SpeedDialItem(stringResource(R.string.transaction_kind_income), AppIcons.Add) {},
            SpeedDialItem(stringResource(R.string.transaction_kind_expense), AppIcons.Remove) {},
        ),
        dialOpen = dialOpen,
    ) {
        Column(Modifier.anchor(HISTORY_TOP_ANCHOR), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
            SearchField(query, {}, stringResource(R.string.transactions_search_hint), Modifier.anchor(HISTORY_SEARCH_ANCHOR))
            Row(
                Modifier.fillMaxWidth().anchor(HISTORY_FILTERS_ANCHOR).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
            ) {
                if (activeFilter != null) FilterPill(activeFilter, active = true, onClick = {}, onClear = {})
                listOf(R.string.nav_accounts, R.string.more_categories, R.string.more_tags, R.string.transaction_form_date)
                    .map { stringResource(it) }
                    .forEach { FilterPill(it, active = false, onClick = {}) }
            }
        }
        Entries(stringResource(R.string.transactions_day_today), today, Modifier.anchor(HISTORY_FIRST_ANCHOR))
        if (yesterday.isNotEmpty()) Entries(stringResource(R.string.transactions_day_yesterday), yesterday)
    }
}

/** A day of History; [first] marks its first entry. */
@Composable
private fun Entries(day: String, entries: List<TransactionItem>, first: Modifier = Modifier) {
    Column {
        SectionHeader(day)
        GroupedCard(Modifier.fillMaxWidth()) {
            entries.forEachIndexed { index, item ->
                TransactionRow(item, {}, if (index == 0) first else Modifier, showShares = true)
            }
        }
    }
}

/** Accounts: the [total] (left out when null), my [own] accounts with their balances and the [debts]; [below] follows. */
@Composable
internal fun GuideScene.AccountsTab(
    own: List<Pair<Account, String>>,
    debts: List<Pair<Account, String>> = emptyList(),
    total: String? = null,
    /** How many of the [own] and [debts] the total counts, for the line beside it. */
    counted: Int = own.size,
    /** All the app has on this tab: the add button, the total's bar, the debts it leaves out and their two sums. */
    complete: Boolean = false,
    below: @Composable ColumnScope.() -> Unit = {},
) {
    TabScreen(
        Tab.ACCOUNTS,
        actions = { AccountsActions() },
        fab = if (complete) stringResource(R.string.fab_account) else null,
    ) {
        Column {
            if (total != null) {
                Column(Modifier.anchor(ACCOUNTS_TOTAL_ANCHOR)) {
                    SampleTotal(
                        total,
                        counted,
                        own.size + debts.size,
                        parts = if (complete) own else emptyList(),
                        debts = if (complete) debts else emptyList(),
                    )
                }
            }
            SectionHeader(stringResource(R.string.account_group_accounts))
            GroupedCard(Modifier.fillMaxWidth().anchor(ACCOUNTS_OWN_ANCHOR)) {
                own.forEachIndexed { index, (account, balance) ->
                    if (index > 0) FinoraDivider(start = ListRowInset, end = ListRowInset)
                    AccountRow(account.with(balance), SampleTrends[index % SampleTrends.size], {}, null)
                }
            }
        }
        if (debts.isNotEmpty()) {
            Column {
                SectionHeader(
                    stringResource(R.string.account_group_debts),
                    trailing = { if (complete) DebtTotalsText(sumsOf(debts)) },
                )
                GroupedCard(Modifier.fillMaxWidth().anchor(ACCOUNTS_DEBTS_ANCHOR)) {
                    debts.forEachIndexed { index, (person, balance) ->
                        if (index > 0) FinoraDivider(start = ListRowInset, end = ListRowInset)
                        AccountRow(person.with(balance), null, {}, null)
                    }
                }
            }
        }
        below()
    }
}

/** The round buttons beside the title of Accounts. */
@Composable
internal fun AccountsActions() {
    RoundIconButton(AppIcons.Reorder, null, {})
    RoundIconButton(AppIcons.Transfer, null, {})
}

/** The big total of the Accounts tab, "3 accounts" or "2 of 4 accounts" beside it. */
@Composable
internal fun SampleTotal(
    total: String,
    counted: Int,
    all: Int,
    approximate: Boolean = false,
    /** The accounts of the total in its currency, for the bar of their shares. */
    parts: List<Pair<Account, String>> = emptyList(),
    /** Debts the total leaves out, for the line that says so. */
    debts: List<Pair<Account, String>> = emptyList(),
) {
    val basis = EstimateBasis(usesConversion = approximate, hasOutdatedRate = false)
    val valuation = ValuationCardState(
        Estimate(money(total).amountMinor, Eur, basis),
        emptyList(),
        null,
        types = if (debts.isEmpty()) emptyList() else listOf(leftOut(debts)),
        countedAccounts = counted,
        allAccounts = all,
    )
    val state = AccountsUiState(
        loading = false,
        active = parts.map { (account, balance) -> account.with(balance) },
        valuation = valuation,
        displayCurrency = Eur,
        shares = accountShares(parts.map { (account, balance) -> account.id to money(balance).amountMinor }),
    )
    AccountsTotalHeader(state, valuation, {}, {})
}

private fun leftOut(debts: List<Pair<Account, String>>) = TypeTotal(
    AccountType.DEBT,
    Estimate(debts.sumOf { money(it.second).amountMinor }, Eur, EstimateBasis.NATIVE),
    excluded = emptyList(),
    hasBalance = true,
    counted = false,
)

/** What is owed to me and what I owe. */
private fun sumsOf(debts: List<Pair<Account, String>>): DebtTotals {
    val amounts = debts.map { money(it.second).amountMinor }
    fun sum(side: List<Long>) = if (side.isEmpty()) null else Estimate(side.sum(), Eur, EstimateBasis.NATIVE)
    return DebtTotals(owedToMe = sum(amounts.filter { it > 0 }), iOwe = sum(amounts.filter { it < 0 }))
}

internal val SampleTrends = listOf(
    AccountTrend(listOf(30, 34, 31, 38, 36, 42), 12_000),
    AccountTrend(listOf(12, 11, 13, 9, 8, 6), -4_000),
    AccountTrend(listOf(4, 6, 10, 16, 22, 24), 20_000),
    AccountTrend(listOf(14, 13, 15, 14, 16, 18), 6_000),
)

/** Stats: its tabs with [tab] open, then the [content]. */
@Composable
internal fun GuideScene.StatisticsTab(tab: StatsTab = StatsTab.EXPENSES, content: @Composable ColumnScope.() -> Unit) {
    TabScreen(Tab.STATISTICS, actions = { RoundIconButton(AppIcons.Filter, null, {}) }) {
        StatsTabs(tab, {}, Modifier.anchor(STATS_TABS_ANCHOR))
        content()
    }
}

/** A line of spending over a month, in cents. */
private val SampleSpending: List<Long?> = listOf(1_200L, 3_900, 2_100, 5_400, 1_800, 2_600, 12_000, 3_100, 1_400, 4_700, 2_300, 3_800)

/** The trend card of Stats without its gestures. */
@Composable
internal fun GuideScene.SampleTrend(modifier: Modifier = Modifier, values: List<Long?> = SampleSpending, color: Color? = null) {
    GroupedCard(modifier.fillMaxWidth()) {
        WaveChart(
            values,
            Modifier.fillMaxWidth().padding(FinoraSpacing.lg).height(StatsChartHeight),
            label = { "" },
            color = color,
            live = !still,
        )
    }
}

/**
 * Categories with what was spent on them; [open] ones can be entered. The biggest first. [counts] are their numbers of
 * entries, three each when left out.
 */
@Composable
internal fun SampleCategories(
    lines: List<Triple<Category, String, Boolean>>,
    breadcrumb: List<Category> = emptyList(),
    counts: List<Int> = lines.map { SAMPLE_COUNT },
) {
    val total = lines.sumOf { money(it.second).amountMinor }
    val report = CategoryReport(
        total = sampleCell(total),
        previousTotal = null,
        totalDelta = null,
        levelTotal = sampleCell(total),
        breadcrumb = breadcrumb,
        lines = lines.mapIndexed { index, (category, amount, open) ->
            val minor = money(amount).amountMinor
            CategoryLine(DrillRow(category.id, category, sampleCell(minor, counts[index]), isDirect = false, hasChildren = open), Share((minor * 1000 / total).toInt()), null, null)
        },
        split = TopSplit(lines.map { (category, amount, open) -> DrillRow(category.id, category, sampleCell(money(amount).amountMinor), false, open) }, null, null),
        emptyChildren = emptyList(),
        allDirect = false,
        drillShare = if (breadcrumb.isEmpty()) null else Share(FULL_SHARE),
    )
    CategoryCard(report, Measure.EXPENSE, TransactionFilter(), false, breadcrumb + lines.map { it.first }, {}, {}, {})
}

/** A share in tenths of a percent. */
private const val FULL_SHARE = 1000

/** Entries in a cell nobody looks at closely. */
private const val SAMPLE_COUNT = 3

internal fun sampleCell(minor: Long, count: Int = SAMPLE_COUNT) = Cell(Estimate(minor, Eur, EstimateBasis.NATIVE), count, emptySet(), false, null)
