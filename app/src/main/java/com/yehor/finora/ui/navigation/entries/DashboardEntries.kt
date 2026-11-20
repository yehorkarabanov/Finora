package com.yehor.finora.ui.navigation.entries

import androidx.navigation3.runtime.EntryProviderScope
import com.yehor.finora.ui.analytics.DashboardActions
import com.yehor.finora.ui.analytics.DashboardScreen
import com.yehor.finora.ui.common.AddOperationActions
import com.yehor.finora.ui.navigation.AccountNew
import com.yehor.finora.ui.navigation.DashboardRoute
import com.yehor.finora.ui.navigation.FinoraNavigator
import com.yehor.finora.ui.navigation.FinoraRoute
import com.yehor.finora.ui.navigation.Recurring
import com.yehor.finora.ui.navigation.RecurringDetail
import com.yehor.finora.ui.navigation.TransactionsPreset
import com.yehor.finora.ui.navigation.editRoute
import com.yehor.finora.ui.navigation.of
import com.yehor.finora.ui.navigation.rememberNavigate

fun EntryProviderScope<FinoraRoute>.dashboardEntries(navigator: FinoraNavigator) {
    entry<DashboardRoute> {
        val navigate = rememberNavigate(navigator)
        val add = AddOperationActions.of(navigate)
        DashboardScreen(
            DashboardActions(
                onAddTransaction = add.onExpense,
                onAddIncome = add.onIncome,
                onAddTransfer = add.onTransfer,
                onAddAccount = { navigate(AccountNew) },
                onOpenTransactions = { navigate(TransactionsPreset.of(it)) },
                onOpenTransaction = { navigate(it.editRoute()) },
                onOpenSchedule = { navigate(RecurringDetail(it)) },
                onOpenRecurring = { navigate(Recurring) },
            ),
        )
    }
}
