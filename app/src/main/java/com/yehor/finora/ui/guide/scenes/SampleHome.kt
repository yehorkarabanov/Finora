package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.chart.WaveChart
import com.yehor.finora.designsystem.component.button.QuickAction
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.layout.EqualColumns
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.analytics.BucketUnit
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.EstimateBasis
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.ui.analytics.HomeChart
import com.yehor.finora.ui.analytics.HomeHero
import com.yehor.finora.ui.analytics.HomeMode
import com.yehor.finora.ui.analytics.HomePeriod
import com.yehor.finora.ui.common.TransactionRow
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.navigation.Tab
import java.time.LocalDate

/** Anchors of [HomeTab]. */
internal const val HOME_MORE_ANCHOR = "home:more"
internal const val HOME_RESULT_ANCHOR = "home:result"
internal const val QUICK_EXPENSE_ANCHOR = "home:expense"
internal const val QUICK_TRANSFER_ANCHOR = "home:transfer"

/** The chart on the drawn Home: lower than the real one, so the recent entries fit below. */
private val HomeChartHeight = 120.dp

/** A month that went well, in cents: salary early on, spending after it. */
private val SampleMonth: List<Long?> = listOf(0L, -4_200, -9_800, 182_000, 171_500, 168_000, 149_000, 144_500, 139_000, 121_000, 118_400, 109_500)

/**
 * Home: the month's result, its chart, the quick buttons and [recent] entries; [added] opens a new one on top. [spent]
 * (in cents) comes on top of the month's expenses, for a picture where the new entry has to add up.
 */
@Composable
internal fun GuideScene.HomeTab(
    recent: List<TransactionItem>,
    added: TransactionItem? = null,
    addedShown: Boolean = false,
    spent: Long = 0,
) {
    val month = remember(spent) { sampleMonth(spent) }
    TabScreen(
        Tab.DASHBOARD,
        actions = { Box(Modifier.anchor(HOME_MORE_ANCHOR)) { RoundIconButton(AppIcons.NavMore, null, {}) } },
    ) {
        Column(Modifier.anchor(HOME_RESULT_ANCHOR)) {
            SampleResult(month)
            GroupedCard(Modifier.fillMaxWidth()) {
                WaveChart(
                    month.values,
                    Modifier.fillMaxWidth().padding(FinoraSpacing.lg).height(HomeChartHeight),
                    zeroLine = true,
                    label = { "" },
                    live = !still,
                )
            }
        }
        EqualColumns(FinoraSpacing.xs, Modifier.fillMaxWidth()) {
            QuickAction(
                stringResource(R.string.transaction_kind_expense),
                AppIcons.Expense,
                {},
                Modifier.anchor(QUICK_EXPENSE_ANCHOR),
                primary = true,
            )
            QuickAction(stringResource(R.string.transaction_kind_income), AppIcons.Income, {})
            QuickAction(
                stringResource(R.string.transaction_kind_transfer),
                AppIcons.Transfer,
                {},
                Modifier.anchor(QUICK_TRANSFER_ANCHOR),
            )
            QuickAction(stringResource(R.string.quick_recurring), AppIcons.Recurring, {})
        }
        Column {
            SectionHeader(stringResource(R.string.dashboard_recent))
            GroupedCard(Modifier.fillMaxWidth()) {
                if (added != null) Appear(addedShown) { TransactionRow(added, {}) }
                recent.forEach { TransactionRow(it, {}) }
            }
        }
    }
}

/** "Net in December" with a good number, as Home shows it. */
@Composable
private fun SampleResult(month: HomeChart) {
    val today = remember { LocalDate.now() }
    val period = remember(today) { HomePeriod.current(HomeMode.DAYS, today) }
    HomeHero(period, today, month, onOpenTransactions = {})
}

private fun sampleMonth(spent: Long) = HomeChart(
    unit = BucketUnit.DAY,
    buckets = emptyList(),
    values = SampleMonth.dropLast(1) + (109_500 - spent),
    net = cell(109_500 - spent),
    income = cell(191_800),
    expense = cell(82_300 + spent),
    currencyApprox = false,
)

private fun cell(minor: Long) = Cell(Estimate(minor, Eur, EstimateBasis.NATIVE), 1, emptySet(), false, null)

/** Three ordinary entries of today, for a list that needs something in it. */
@Composable
internal fun sampleRecent(accounts: SampleAccounts = sampleAccounts()): List<TransactionItem> = listOf(
    sampleEntry(1, stringResource(R.string.guide_sample_coffee), sampleCategory("restaurants_cafes"), accounts.card, "3.50", hour = 9),
    sampleEntry(2, null, sampleCategory("taxi"), accounts.cash, "11.00", hour = 8, minute = 30),
    sampleEntry(3, null, sampleCategory("pharmacy"), accounts.card, "7.90", hour = 8),
)

/** What was there the day before [sampleRecent]. */
@Composable
internal fun sampleYesterday(accounts: SampleAccounts = sampleAccounts()): List<TransactionItem> = listOf(
    sampleEntry(4, stringResource(R.string.guide_sample_ticket), sampleCategory("entertainment"), accounts.card, "12", hour = 19),
    sampleEntry(5, null, sampleCategory("taxi"), accounts.cash, "9.40", hour = 18, minute = 20),
    sampleEntry(6, stringResource(R.string.guide_sample_supermarket), sampleCategory("groceries"), accounts.card, "31.80", hour = 17, minute = 45),
)
