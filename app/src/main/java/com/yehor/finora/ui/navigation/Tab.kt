package com.yehor.finora.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons

/** The four bottom-bar tabs, in bar order. */
enum class Tab(
    val root: TabRoot,
    @StringRes val label: Int,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    DASHBOARD(DashboardRoute, R.string.nav_dashboard, AppIcons.NavDashboard, AppIcons.NavDashboardSelected),
    TRANSACTIONS(TransactionsRoute, R.string.nav_transactions, AppIcons.NavTransactions, AppIcons.NavTransactionsSelected),
    ACCOUNTS(AccountsRoute, R.string.nav_accounts, AppIcons.NavAccounts, AppIcons.NavAccountsSelected),
    STATISTICS(StatisticsRoute, R.string.nav_statistics, AppIcons.NavStatistics, AppIcons.NavStatisticsSelected),
}
