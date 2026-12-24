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
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.navigation.SpeedDialItem
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.account.Account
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
import com.yehor.finora.ui.accounts.ValuationCardState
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

/** The first entry of today's group. */
internal const val HISTORY_FIRST_ANCHOR = "history:first"

/** Anchors of [AccountsTab]. */
internal const val ACCOUNTS_TOTAL_ANCHOR = "accounts:total"
internal const val ACCOUNTS_OWN_ANCHOR = "accounts:own"
internal const val ACCOUNTS_DEBTS_ANCHOR = "accounts:debts"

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
    /** Lines that belong to today's first entry, under its row. */
    underFirst: (@Composable () -> Unit)? = null,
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
            SpeedDialItem(stringResource(R.string.transaction_kind_income), AppIcons.Income) {},
            SpeedDialItem(stringResource(R.string.transaction_kind_expense), AppIcons.Expense) {},
        ),
        dialOpen = dialOpen,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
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
        Entries(stringResource(R.string.transactions_day_today), today, Modifier.anchor(HISTORY_FIRST_ANCHOR), underFirst)
        if (yesterday.isNotEmpty()) Entries(stringResource(R.string.transactions_day_yesterday), yesterday)
    }
}

/** A day of History; [first] marks its first entry, [underFirst] follows it. */
@Composable
private fun Entries(day: String, entries: List<TransactionItem>, first: Modifier = Modifier, underFirst: (@Composable () -> Unit)? = null) {
    Column {
        SectionHeader(day)
        GroupedCard(Modifier.fillMaxWidth()) {
            entries.forEachIndexed { index, item ->
                TransactionRow(item, {}, if (index == 0) first else Modifier, showShares = true)
                if (index == 0) underFirst?.invoke()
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
    /** How each of the [own] went this month, when the story has changed their balances. */
    trends: List<AccountTrend> = SampleTrends,
    below: @Composable ColumnScope.() -> Unit = {},
) {
    TabScreen(
        Tab.ACCOUNTS,
        actions = {
            RoundIconButton(AppIcons.Reorder, null, {})
            RoundIconButton(AppIcons.Transfer, null, {})
        },
    ) {
        Column {
            if (total != null) {
                Column(Modifier.anchor(ACCOUNTS_TOTAL_ANCHOR)) { SampleTotal(total, counted, own.size + debts.size) }
            }
            SectionHeader(stringResource(R.string.account_group_accounts))
            GroupedCard(Modifier.fillMaxWidth().anchor(ACCOUNTS_OWN_ANCHOR)) {
                own.forEachIndexed { index, (account, balance) -> AccountRow(account.with(balance), trends[index % trends.size], {}, null) }
            }
        }
        if (debts.isNotEmpty()) {
            Column {
                SectionHeader(stringResource(R.string.account_group_debts))
                GroupedCard(Modifier.fillMaxWidth().anchor(ACCOUNTS_DEBTS_ANCHOR)) {
                    debts.forEach { (person, balance) -> AccountRow(person.with(balance), null, {}, null) }
                }
            }
        }
        below()
    }
}

/** The big total of the Accounts tab, "3 accounts" or "2 of 4 accounts" beside it. */
@Composable
internal fun SampleTotal(total: String, counted: Int, all: Int, approximate: Boolean = false) {
    val basis = EstimateBasis(usesConversion = approximate, hasOutdatedRate = false)
    val valuation = ValuationCardState(
        Estimate(money(total).amountMinor, Eur, basis),
        emptyList(),
        null,
        countedAccounts = counted,
        allAccounts = all,
    )
    AccountsTotalHeader(AccountsUiState(loading = false, valuation = valuation, displayCurrency = Eur), valuation, {}, {})
}

private val SampleTrends = listOf(
    AccountTrend(listOf(30, 34, 31, 38, 36, 42), 12_000),
    AccountTrend(listOf(12, 11, 13, 9, 8, 6), -4_000),
    AccountTrend(listOf(4, 6, 10, 16, 22, 24), 20_000),
    AccountTrend(listOf(14, 13, 15, 14, 16, 18), 6_000),
)

/** Stats: its tabs with [tab] open, then the [content]. */
@Composable
internal fun GuideScene.StatisticsTab(tab: StatsTab = StatsTab.EXPENSES, content: @Composable ColumnScope.() -> Unit) {
    TabScreen(Tab.STATISTICS, actions = { RoundIconButton(AppIcons.Filter, null, {}) }) {
        StatsTabs(tab, {})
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

/** Categories with what was spent on them; [open] ones can be entered. The biggest first. */
@Composable
internal fun SampleCategories(lines: List<Triple<Category, String, Boolean>>, breadcrumb: List<Category> = emptyList()) {
    val total = lines.sumOf { money(it.second).amountMinor }
    val report = CategoryReport(
        total = sampleCell(total),
        previousTotal = null,
        totalDelta = null,
        levelTotal = sampleCell(total),
        breadcrumb = breadcrumb,
        lines = lines.map { (category, amount, open) ->
            val minor = money(amount).amountMinor
            CategoryLine(DrillRow(category.id, category, sampleCell(minor), isDirect = false, hasChildren = open), Share((minor * 1000 / total).toInt()), null, null)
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

internal fun sampleCell(minor: Long, count: Int = 3) = Cell(Estimate(minor, Eur, EstimateBasis.NATIVE), count, emptySet(), false, null)
