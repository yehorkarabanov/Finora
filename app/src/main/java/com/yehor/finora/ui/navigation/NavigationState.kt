package com.yehor.finora.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.compose.runtime.mutableIntStateOf

/** What survives configuration change and process death: the four histories and the current tab. */
class NavigationState internal constructor(val navigator: FinoraNavigator)

@Composable
fun rememberNavigationState(): NavigationState {
    val currentTab = rememberSaveable { mutableStateOf(Tab.DASHBOARD) }
    val tabVisit = rememberSaveable { mutableIntStateOf(0) }
    val dashboard = rememberNavBackStack(DashboardRoute)
    val transactions = rememberNavBackStack(TransactionsRoute)
    val accounts = rememberNavBackStack(AccountsRoute)
    val statistics = rememberNavBackStack(StatisticsRoute)
    return remember(dashboard, transactions, accounts, statistics) {
        val stacks: Map<Tab, NavBackStack<NavKey>> = mapOf(
            Tab.DASHBOARD to dashboard,
            Tab.TRANSACTIONS to transactions,
            Tab.ACCOUNTS to accounts,
            Tab.STATISTICS to statistics,
        )
        NavigationState(FinoraNavigator(stacks, currentTab, tabVisit))
    }
}
