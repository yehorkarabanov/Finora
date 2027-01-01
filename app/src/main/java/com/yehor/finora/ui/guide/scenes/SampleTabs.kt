package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.chart.WaveChart
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.list.TileIconShape
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.navigation.SpeedDialItem
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.widgets
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.EstimateBasis
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.ui.accounts.AccountRow
import com.yehor.finora.ui.accounts.AccountTrend
import com.yehor.finora.ui.accounts.AccountsPicture
import com.yehor.finora.ui.accounts.AccountsTotal
import com.yehor.finora.ui.accounts.AccountsUiState
import com.yehor.finora.ui.accounts.DebtTotalsText
import com.yehor.finora.ui.accounts.TypeTotal
import com.yehor.finora.ui.accounts.ValuationCardState
import com.yehor.finora.ui.accounts.accountShares
import com.yehor.finora.ui.accounts.debtTotals
import com.yehor.finora.ui.analytics.StatsTab
import com.yehor.finora.ui.analytics.StatsTabs
import com.yehor.finora.ui.common.SettledFold
import com.yehor.finora.ui.common.TransactionRow
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.navigation.Tab
import com.yehor.finora.ui.operations.DayFigure
import com.yehor.finora.ui.operations.dayNet
import java.time.LocalDate

/*
 * The other three tabs of the drawn phone (Home is in SampleHome.kt), for every chapter that passes through them.
 */

/** Anchors of [HistoryTab]. */
internal const val HISTORY_SEARCH_ANCHOR = "history:search"
internal const val HISTORY_FILTERS_ANCHOR = "history:filters"

/** The search and the filters together. */
internal const val HISTORY_TOP_ANCHOR = "history:top"

/** The filter pill for categories. */
internal const val HISTORY_CATEGORIES_ANCHOR = "history:categories"

/** The first entry of today's group, and of yesterday's. */
internal const val HISTORY_FIRST_ANCHOR = "history:first"
internal const val HISTORY_YESTERDAY_ANCHOR = "history:yesterday"

/** Anchors of [AccountsTab]. */
internal const val ACCOUNTS_TOTAL_ANCHOR = "accounts:total"
internal const val ACCOUNTS_OWN_ANCHOR = "accounts:own"
internal const val ACCOUNTS_DEBTS_ANCHOR = "accounts:debts"

/** What [StatisticsTab] can show: expenses, income, tags, accounts. */
internal const val STATS_TABS_ANCHOR = "stats:tabs"

/** History: the search with [query] typed in, the filter pills and [today]'s entries, older ones below. */
@Composable
internal fun GuideScene.HistoryTab(
    today: List<TransactionItem>,
    yesterday: List<TransactionItem> = emptyList(),
    query: String = "",
    /** The label of the pill that is on, if one is. */
    activeFilter: String? = null,
    dialOpen: Boolean = false,
    /** The category the list is narrowed to: the categories pill is on and says its name. */
    category: String? = null,
) {
    val searchShown = !MaterialTheme.widgets || query.isNotEmpty()
    TabScreen(
        Tab.TRANSACTIONS,
        actions = { HistoryActions(if (searchShown) Modifier else Modifier.anchor(HISTORY_SEARCH_ANCHOR)) },
        fab = stringResource(R.string.transactions_add),
        dial = listOf(
            SpeedDialItem(stringResource(R.string.transaction_kind_recurring), AppIcons.Calendar) {},
            SpeedDialItem(stringResource(R.string.transaction_kind_transfer), AppIcons.Transfer) {},
            SpeedDialItem(stringResource(R.string.transaction_kind_income), AppIcons.Add) {},
            SpeedDialItem(stringResource(R.string.transaction_kind_expense), AppIcons.Remove) {},
        ),
        dialOpen = dialOpen,
    ) {
        Column(Modifier.anchor(HISTORY_TOP_ANCHOR), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
            if (searchShown) SearchField(query, {}, stringResource(R.string.transactions_search_hint), Modifier.anchor(HISTORY_SEARCH_ANCHOR))
            Row(
                Modifier.fillMaxWidth().anchor(HISTORY_FILTERS_ANCHOR).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
            ) {
                if (activeFilter != null) FilterPill(activeFilter, active = true, onClick = {}, onClear = {})
                FilterPill(stringResource(R.string.nav_accounts), active = false, onClick = {})
                FilterPill(
                    category ?: stringResource(R.string.more_categories),
                    active = category != null,
                    onClick = {},
                    modifier = Modifier.anchor(HISTORY_CATEGORIES_ANCHOR),
                    onClear = {},
                )
                listOf(R.string.more_tags, R.string.transaction_form_date, R.string.filter_amount_short)
                    .map { stringResource(it) }
                    .forEach { FilterPill(it, active = false, onClick = {}) }
            }
        }
        if (today.isNotEmpty()) {
            Entries(stringResource(R.string.transactions_day_today), LocalDate.now(), today, Modifier.anchor(HISTORY_FIRST_ANCHOR))
        }
        if (yesterday.isNotEmpty()) {
            Entries(stringResource(R.string.transactions_day_yesterday), LocalDate.now().minusDays(1), yesterday, Modifier.anchor(HISTORY_YESTERDAY_ANCHOR))
        }
    }
}

/** A day of History; [first] marks its first entry, [underFirst] follows it. */
@Composable
private fun Entries(day: String, date: LocalDate, entries: List<TransactionItem>, first: Modifier = Modifier) = HistoryDay(day, date, dayNet(entries)) {
    entries.forEachIndexed { index, item ->
        TransactionRow(item, {}, if (index == 0) first else Modifier, showShares = true, brief = MaterialTheme.widgets)
    }
}

/** A day of History as the app shows it: under its [title], or as one card with the [date] at its top. */
@Composable
internal fun HistoryDay(title: String, date: LocalDate, net: Money?, modifier: Modifier = Modifier, entries: @Composable () -> Unit) {
    if (MaterialTheme.widgets) {
        GroupedCard(modifier.fillMaxWidth()) {
            DayFigure(date, net, onClick = {})
            entries()
        }
    } else {
        TitledSection(title, modifier) { GroupedCard(Modifier.fillMaxWidth()) { entries() } }
    }
}

/**
 * Accounts: the [total] (left out when null), my [own] accounts with their balances and the [debts] with their two sums;
 * [below] follows.
 */
@Composable
internal fun GuideScene.AccountsTab(
    own: List<Pair<Account, String>>,
    debts: List<Pair<Account, String>> = emptyList(),
    total: String? = null,
    /** How many of the [own] and [debts] the total counts, for the line beside it. */
    counted: Int = own.size,
    /** How many debts are folded away because nobody owes anybody. */
    settled: Int = 0,
    /** The types in use, for the line under the total that names those it leaves out. */
    types: List<TypeTotal> = if (debts.isEmpty()) emptyList() else listOf(sampleTypeTotal(AccountType.DEBT, debts, counted = false)),
    /** All the app has on this tab: the add button and the bar under the total as well. */
    complete: Boolean = false,
    /** An account's month, from the usual one: for a picture in which its balance changes (see [after]). */
    trend: (Account, AccountTrend) -> AccountTrend = { _, usual -> usual },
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
                        own.size + debts.size + settled,
                        types = types,
                        parts = if (complete) own else emptyList(),
                    )
                }
            }
            SectionHeader(stringResource(R.string.account_group_accounts))
            val items = own.map { (account, balance) -> account.with(balance) }
            val trends = { index: Int -> trend(items[index].account, SampleTrends[index % SampleTrends.size]) }
            Box(Modifier.fillMaxWidth().anchor(ACCOUNTS_OWN_ANCHOR)) {
                AccountsPicture(items, trends) {
                    GroupedCard(Modifier.fillMaxWidth()) {
                        items.forEachIndexed { index, item ->
                            if (index > 0) FinoraDivider(start = ListRowInset, end = ListRowInset)
                            AccountRow(item, trends(index), {}, null)
                        }
                    }
                }
            }
        }
        if (debts.isNotEmpty() || settled > 0) Debts(debts, settled)
        below()
    }
}

@Composable
private fun GuideScene.Debts(debts: List<Pair<Account, String>>, settled: Int) {
    val people = debts.map { (person, balance) -> person.with(balance) }
    Column {
        SectionHeader(
            stringResource(R.string.account_group_debts),
            trailing = { debtTotals(people, Eur, RateTable.EMPTY, now = 0)?.let { DebtTotalsText(it) } },
        )
        GroupedCard(Modifier.fillMaxWidth().anchor(ACCOUNTS_DEBTS_ANCHOR)) {
            people.forEachIndexed { index, person ->
                if (index > 0) FinoraDivider(start = ListRowInset, end = ListRowInset)
                AccountRow(person, null, {}, null)
            }
            Appear(settled > 0) {
                Column {
                    if (people.isNotEmpty()) FinoraDivider(start = ListRowInset, end = ListRowInset)
                    SettledFold(settled, iconShape = TileIconShape) {}
                }
            }
        }
    }
}

/** The round buttons beside the title of History and of Accounts. */
@Composable
internal fun HistoryActions(search: Modifier = Modifier) {
    if (MaterialTheme.widgets) RoundIconButton(AppIcons.Search, null, {}, search)
    RoundActions(AppIcons.Sort, AppIcons.More)
}

@Composable
internal fun AccountsActions() = RoundActions(AppIcons.Reorder, AppIcons.Transfer)

/** The big total of the Accounts tab, "3 accounts" or "2 of 4 accounts" beside it. */
@Composable
internal fun SampleTotal(
    total: String,
    counted: Int,
    all: Int,
    approximate: Boolean = false,
    currency: Currency = Eur,
    /** The types in use, for the line that names those the total leaves out. */
    types: List<TypeTotal> = emptyList(),
    /** The accounts of the total in its currency, for the bar of their shares. */
    parts: List<Pair<Account, String>> = emptyList(),
    sum: Modifier = Modifier,
) {
    val basis = EstimateBasis(usesConversion = approximate, hasOutdatedRate = false)
    val valuation = ValuationCardState(
        Estimate(money(total, currency).amountMinor, currency, basis),
        emptyList(),
        null,
        types,
        countedAccounts = counted,
        allAccounts = all,
    )
    val state = AccountsUiState(
        loading = false,
        active = parts.map { (account, balance) -> account.with(balance) },
        valuation = valuation,
        displayCurrency = currency,
        shares = accountShares(parts.map { (account, balance) -> account.id to money(balance, currency).amountMinor }),
    )
    AccountsTotal(state, valuation, {}, {}, sum)
}

/** All accounts of a [type] together, for the total's sheet and the line under the total. */
internal fun sampleTypeTotal(type: AccountType, sum: String, counted: Boolean) =
    sampleTypeTotal(type, money(sum).amountMinor, counted)

private fun sampleTypeTotal(type: AccountType, accounts: List<Pair<Account, String>>, counted: Boolean) =
    sampleTypeTotal(type, accounts.sumOf { money(it.second).amountMinor }, counted)

private fun sampleTypeTotal(type: AccountType, sum: Long, counted: Boolean) =
    TypeTotal(type, Estimate(sum, Eur, EstimateBasis.NATIVE), emptyList(), hasBalance = true, counted)

/** What has just happened on the accounts, for the end of [AccountsTab]: an entry opens in its place once its flag is set. */
@Composable
internal fun GuideScene.AccountEntries(entries: List<Pair<TransactionItem, Boolean>>) {
    Appear(entries.any { it.second }) {
        TitledSection(stringResource(R.string.nav_transactions)) {
            GroupedCard(Modifier.fillMaxWidth()) {
                entries.forEach { (entry, shown) -> Appear(shown) { TransactionRow(entry, {}) } }
            }
        }
    }
}

/** The same month with [change] more on the account. */
internal fun AccountTrend.after(change: String) = copy(monthChange = (monthChange ?: 0) + money(change).amountMinor)

internal val SampleTrends = listOf(
    AccountTrend(listOf(30, 34, 31, 38, 36, 42), 12_000),
    AccountTrend(listOf(12, 11, 13, 9, 8, 6), -4_000),
    AccountTrend(listOf(4, 6, 10, 16, 22, 24), 20_000),
    AccountTrend(listOf(14, 13, 15, 14, 16, 18), 6_000),
)

/** Stats: its tabs with [tab] open, then the [content]. */
@Composable
internal fun GuideScene.StatisticsTab(tab: StatsTab = StatsTab.EXPENSES, content: @Composable ColumnScope.() -> Unit) {
    TabScreen(Tab.STATISTICS, actions = { RoundActions(AppIcons.Filter) }) {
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
            Modifier.fillMaxWidth().padding(FinoraSpacing.lg).height(Dimens.Guide.StatsChartHeight),
            label = { "" },
            color = color,
            live = !still,
        )
    }
}

/** Entries in a cell nobody looks at closely. */
private const val SAMPLE_COUNT = 3

internal fun sampleCell(minor: Long, count: Int = SAMPLE_COUNT) = Cell(Estimate(minor, Eur, EstimateBasis.NATIVE), count, emptySet(), false, null)
