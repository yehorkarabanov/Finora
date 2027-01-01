package com.yehor.finora.ui.analytics

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.analytics.UpcomingItem
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.EstimateBasis
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.recurring.RecurrenceRule
import com.yehor.finora.domain.recurring.RecurrenceUnit
import com.yehor.finora.domain.recurring.RecurringSchedule
import com.yehor.finora.domain.recurring.ScheduleStatus
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.MutableStateFlow

/** Kinds of Home for pictures and tests. FULL has everything, YEAR shows months, MANY a hundred thousand, NO_RATE an amount without a rate. */
internal enum class HomeSample { POSITIVE, NEGATIVE, EMPTY, NO_ACCOUNTS, FULL, YEAR, MANY, NO_RATE, CONVERTED }

@Preview(showBackground = true, heightDp = 1200)
@Composable
internal fun HomePositivePreview() = HomePreview(dark = false, HomeSample.POSITIVE)

@Preview(showBackground = true, heightDp = 1200, backgroundColor = 0xFF121314)
@Composable
private fun HomePositiveDarkPreview() = HomePreview(dark = true, HomeSample.POSITIVE)

@Preview(showBackground = true, heightDp = 1200)
@Composable
private fun HomeConvertedPreview() = HomePreview(dark = false, HomeSample.CONVERTED)

@Preview(showBackground = true, heightDp = 1200, backgroundColor = 0xFF121314)
@Composable
private fun HomeConvertedDarkPreview() = HomePreview(dark = true, HomeSample.CONVERTED)

@Preview(showBackground = true, heightDp = 1200)
@Composable
internal fun HomeNegativePreview() = HomePreview(dark = false, HomeSample.NEGATIVE)

@Preview(showBackground = true, heightDp = 1200, backgroundColor = 0xFF121314)
@Composable
private fun HomeNegativeDarkPreview() = HomePreview(dark = true, HomeSample.NEGATIVE)

@Preview(showBackground = true, heightDp = 1200)
@Composable
internal fun HomeNoDataPreview() = HomePreview(dark = false, HomeSample.EMPTY)

@Preview(showBackground = true, heightDp = 1200, backgroundColor = 0xFF121314)
@Composable
private fun HomeNoDataDarkPreview() = HomePreview(dark = true, HomeSample.EMPTY)

@Preview(showBackground = true, heightDp = 800)
@Composable
internal fun HomeNoAccountsPreview() = HomePreview(dark = false, HomeSample.NO_ACCOUNTS)

@Preview(showBackground = true, heightDp = 800, backgroundColor = 0xFF121314)
@Composable
private fun HomeNoAccountsDarkPreview() = HomePreview(dark = true, HomeSample.NO_ACCOUNTS)

@Preview(showBackground = true, heightDp = 1500)
@Composable
internal fun HomeFullPreview() = HomePreview(dark = false, HomeSample.FULL)

@Preview(showBackground = true, heightDp = 1500, backgroundColor = 0xFF121314)
@Composable
private fun HomeFullDarkPreview() = HomePreview(dark = true, HomeSample.FULL)

@Preview(showBackground = true, heightDp = 1200, widthDp = 360)
@Composable
internal fun HomeYearPreview() = HomePreview(dark = false, HomeSample.YEAR)

@Preview(showBackground = true, heightDp = 1200, widthDp = 360, backgroundColor = 0xFF121314)
@Composable
private fun HomeManyDarkPreview() = HomePreview(dark = true, HomeSample.MANY)

@Preview(showBackground = true, heightDp = 1200)
@Composable
internal fun HomeNoRatePreview() = HomePreview(dark = false, HomeSample.NO_RATE)

private const val SCROLLED_BY = 60

@Preview(showBackground = true, heightDp = 640, backgroundColor = 0xFF121314)
@Composable
private fun HomeScrolledDarkPreview() = HomePreview(dark = true, HomeSample.FULL, scrolled = true)

@Preview(showBackground = true, heightDp = 640)
@Composable
internal fun HomeScrolledLightPreview() = HomePreview(dark = false, HomeSample.FULL, scrolled = true)

@Composable
private fun HomePreview(dark: Boolean, sample: HomeSample, scrolled: Boolean = false) = PreviewTheme(dark) {
    val (state, figures) = sampleHome(sample)
    DashboardContent(
        state = state,
        actions = DashboardActions({}, {}, {}, {}, {}, {}, {}, {}),
        chartFor = { MutableStateFlow(requireNotNull(state.chart)) },
        onMode = {},
        onShow = {},
        onRange = { _, _ -> },
        onAccountsChange = {},
        figures = MutableStateFlow(figures),
        // Two cards side by side go out at the top.
        listState = if (scrolled) rememberLazyListState(3, SCROLLED_BY) else rememberLazyListState(),
    )
}

/** Home and, apart from it as in the app, what stands around its chart. */
internal fun sampleHome(sample: HomeSample): Pair<DashboardUiState, HomeFigures> {
    val pln = CurrencyRegistry.get(if (sample == HomeSample.MANY) "UAH" else "PLN")
    val rateless = setOf(CurrencyRegistry.get("USD")).takeIf { sample == HomeSample.NO_RATE }.orEmpty()
    val basis = EstimateBasis(usesConversion = sample == HomeSample.CONVERTED, hasOutdatedRate = false)
    fun cell(minor: Long) = Cell(Estimate(minor, pln, basis).takeIf { rateless.isEmpty() }, 3, rateless, false, null)
    fun account(id: Long, name: String) = Account(id, name, pln, AccountType.BANK, "wallet", null, null, AccountStatus.ACTIVE, 0)
    val today = LocalDate.of(2026, 11, 10)
    val period = HomePeriod.current(if (sample == HomeSample.YEAR) HomeMode.MONTHS else HomeMode.DAYS, today)
    val (unit, buckets) = period.buckets(ZoneOffset.UTC, today)
    val (income, expense) = when (sample) {
        HomeSample.POSITIVE -> List(buckets.size) { if (it == 4) 520_000L else 0L } to List(buckets.size) { if (it % 2 == 0) 31_000L else 9_000L }
        HomeSample.NEGATIVE -> List(buckets.size) { 0L } to List(buckets.size) { 12_000L + it * 1_500L }
        HomeSample.FULL, HomeSample.NO_RATE, HomeSample.YEAR, HomeSample.CONVERTED ->
            List(buckets.size) { if (it == 5) 19_467L else 0L } to List(buckets.size) { if (it % 4 == 3) 0L else (it * 37L % 11 + 1) * 5_400 }
        HomeSample.MANY -> List(buckets.size) { 0L } to List(buckets.size) { 1_234_567L + it * 10_000 }
        HomeSample.EMPTY, HomeSample.NO_ACCOUNTS -> List(buckets.size) { 0L } to List(buckets.size) { 0L }
    }
    val last = period.lastElapsedIndex(today)
    val incomeTotal = income.take(last + 1).sum()
    val expenseTotal = expense.take(last + 1).sum()
    val chart = HomeChart(
        unit = unit,
        buckets = buckets,
        values = homeChartValues(period.mode, income.map(::cell), expense.map(::cell), last),
        net = cell(incomeTotal - expenseTotal),
        income = cell(incomeTotal),
        expense = cell(expenseTotal),
        currencyApprox = sample == HomeSample.CONVERTED,
    )
    val spent = buckets.indices.map { if (it > last || rateless.isNotEmpty()) null else expense[it] }
    fun category(id: Long, name: String, color: Long, percent: Int) =
        TopCategory(id, name, color, CategoryType.EXPENSE, percent, Estimate(expenseTotal * percent / 100, pln, EstimateBasis.NATIVE))
    val figures = HomeFigures(
        unit = unit,
        currency = pln,
        buckets = buckets,
        spent = spent,
        peak = spent.indices.filter { (spent[it] ?: 0L) > 0L }.maxByOrNull { spent[it] ?: 0L },
        average = Estimate(expenseTotal / (last + 1) / 100 * 100, pln, EstimateBasis.NATIVE).takeIf { rateless.isEmpty() },
        quiet = spent.count { it == 0L }.takeIf { rateless.isEmpty() },
        change = 12.takeIf { sample == HomeSample.FULL || sample == HomeSample.YEAR },
        top = if (expenseTotal == 0L || rateless.isNotEmpty()) emptyList() else {
            listOf(category(1, "Food", 0xFFEA6A0C, 38), category(2, "Housing", 0xFF6D4C41, 23), category(3, "Shopping", 0xFFDB2777, 13))
        },
        approx = sample == HomeSample.CONVERTED,
    )
    val accounts = if (sample == HomeSample.NO_ACCOUNTS) emptyList() else listOf(account(1, "Santander"), account(2, "Cash"))
    val upcoming = if (sample != HomeSample.FULL) UpcomingState() else {
        val names = listOf("Groceries for the week", "Cleaning", "Internet")
        UpcomingState(names.mapIndexed { index, name -> UpcomingItem(schedule(index + 1L, name, accounts[0], today), today.plusDays(2L + index)) }, hasActiveSchedules = true)
    }
    val state = DashboardUiState(
        loading = false,
        hasAccounts = sample != HomeSample.NO_ACCOUNTS,
        today = today,
        display = pln,
        homePeriod = period,
        chart = chart,
        accounts = accounts,
        upcoming = upcoming,
    )
    return state to figures
}

private fun schedule(id: Long, name: String, account: Account, today: LocalDate) = RecurringSchedule(
    id, name, TransactionKind.EXPENSE, account, Money(6_000, account.currency), category = null, categoryPath = emptyList(), tags = emptyList(),
    rule = RecurrenceRule(RecurrenceUnit.MONTH, 1), startDate = today, endDate = null, nextDate = today, status = ScheduleStatus.ACTIVE, createdAt = 0, updatedAt = 0,
)
