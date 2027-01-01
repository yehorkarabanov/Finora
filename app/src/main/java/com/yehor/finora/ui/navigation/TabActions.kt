package com.yehor.finora.ui.navigation

import com.yehor.finora.ui.common.TransactionLine
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.navigation.BarAction
import com.yehor.finora.designsystem.component.navigation.NavBarItem
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.operation.RepeatSource
import com.yehor.finora.ui.analytics.monthYearName
import com.yehor.finora.ui.operations.EditorMode
import java.time.LocalDate

/** The last operation that can be written again, and the line that says which it is. */
internal data class RepeatOffer(val source: RepeatSource, val line: TransactionLine)

/** What a held tab offers, the nearest first. */
@Composable
internal fun tabActions(navigator: FinoraNavigator, canTransfer: Boolean, repeat: RepeatOffer?, today: LocalDate): Map<Tab, List<BarAction>> {
    val transfer = BarAction(stringResource(R.string.transaction_kind_transfer), AppIcons.Transfer, enabled = canTransfer) { navigator.navigate(TransactionNew(EditorMode.TRANSFER)) }
    @Composable fun kinds(beside: Boolean) = listOf(
        BarAction(stringResource(R.string.transaction_kind_expense), AppIcons.Expense, beside = beside) { navigator.navigate(TransactionNew(EditorMode.EXPENSE)) },
        BarAction(stringResource(R.string.transaction_kind_income), AppIcons.Income, beside = beside) { navigator.navigate(TransactionNew(EditorMode.INCOME)) },
        BarAction(transfer.label, transfer.icon, transfer.enabled, beside = beside, onPick = transfer.onPick),
        // Not the arrows of schedules everywhere else: "repeat last" has them, in the same menu.
        BarAction(stringResource(R.string.transaction_kind_recurring), AppIcons.Calendar, beside = beside) { navigator.navigate(RecurringNew) },
    )
    val locale = LocalConfiguration.current.locales[0]
    return mapOf(
        Tab.DASHBOARD to kinds(beside = false),
        Tab.TRANSACTIONS to kinds(beside = true) + listOf(
            BarAction(stringResource(R.string.action_search), AppIcons.Search) { navigator.quickAction(Tab.TRANSACTIONS) },
            BarAction(stringResource(R.string.bar_repeat_last), AppIcons.Recurring, enabled = repeat != null, hint = repeat?.line?.title, hintEnd = repeat?.line?.rest) {
                repeat?.let { navigator.navigate(repeatLastRoute(it.source)) }
            },
        ),
        Tab.ACCOUNTS to listOf(
            BarAction(stringResource(R.string.account_form_new_title), AppIcons.Account) { navigator.quickAction(Tab.ACCOUNTS) },
            transfer,
            BarAction(stringResource(R.string.event_new), AppIcons.Event) { navigator.navigate(EventNew) },
        ),
        Tab.STATISTICS to listOf(
            BarAction(stringResource(R.string.period_this_month), AppIcons.Calendar, hint = monthYearName(today, locale)) { navigator.showMonth(0) },
            BarAction(stringResource(R.string.filter_date_last_month), AppIcons.Previous, hint = monthYearName(today.minusMonths(1), locale)) { navigator.showMonth(1) },
            BarAction(stringResource(R.string.bar_choose_period), AppIcons.Calendar) { navigator.quickAction(Tab.STATISTICS) },
        ),
    )
}

/** The tabs as the bottom bar shows them. */
@Composable
internal fun navBarItems(actions: Map<Tab, List<BarAction>> = emptyMap()): List<NavBarItem> = Tab.entries.map {
    NavBarItem(
        stringResource(it.shortLabel),
        stringResource(it.label),
        it.icon(),
        it.selectedIcon(),
        longClickLabel = stringResource(it.quickActionLabel),
        actions = actions[it].orEmpty(),
    )
}
