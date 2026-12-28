package com.yehor.finora.ui.navigation.entries

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation3.runtime.EntryProviderScope
import com.yehor.finora.ui.analytics.DashboardActions
import com.yehor.finora.ui.analytics.DashboardScreen
import com.yehor.finora.ui.analytics.DashboardViewModel
import com.yehor.finora.ui.common.AddOperationActions
import com.yehor.finora.ui.navigation.AccountNew
import com.yehor.finora.ui.navigation.DashboardRoute
import com.yehor.finora.ui.navigation.Data
import com.yehor.finora.ui.navigation.EventDetail
import com.yehor.finora.ui.navigation.Events
import com.yehor.finora.ui.navigation.FinoraNavigator
import com.yehor.finora.ui.navigation.FinoraRoute
import com.yehor.finora.ui.navigation.PaymentSuggestions
import com.yehor.finora.ui.navigation.Recurring
import com.yehor.finora.ui.navigation.Tab
import com.yehor.finora.ui.navigation.TabReselectEffect
import com.yehor.finora.ui.navigation.ResettableTab
import com.yehor.finora.ui.navigation.TabSnapshot
import com.yehor.finora.ui.navigation.RecurringDetail
import com.yehor.finora.ui.navigation.TransactionsPreset
import com.yehor.finora.ui.navigation.editRoute
import com.yehor.finora.ui.navigation.of
import com.yehor.finora.ui.navigation.rememberNavigate

fun EntryProviderScope<FinoraRoute>.dashboardEntries(navigator: FinoraNavigator, onTabReset: (ResettableTab, TabSnapshot) -> Unit) {
    entry<DashboardRoute> {
        val navigate = rememberNavigate(navigator)
        val viewModel = hiltViewModel<DashboardViewModel>()
        val listState = rememberLazyListState()
        TabReselectEffect(Tab.DASHBOARD, navigator, listState, viewModel, onTabReset)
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
                onOpenEvents = { navigate(Events) },
                onOpenEvent = { navigate(EventDetail(it)) },
                onOpenPayments = { navigate(PaymentSuggestions) },
                onRestore = { navigate(Data) },
            ),
            viewModel,
            listState = listState,
            guide = { HomeGuide(navigate) },
        )
    }
}
