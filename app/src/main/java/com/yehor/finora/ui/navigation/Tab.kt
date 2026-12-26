package com.yehor.finora.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons

/** The four bottom-bar tabs, in bar order. */
enum class Tab(
    val root: TabRoot,
    /** Full screen name, for screen readers. */
    @StringRes val label: Int,
    /** Fits the nav bar at 11sp. */
    @StringRes val shortLabel: Int,
    @StringRes val quickActionLabel: Int,
    val icon: @Composable () -> ImageVector,
    val selectedIcon: @Composable () -> ImageVector,
) {
    DASHBOARD(DashboardRoute, R.string.nav_dashboard, R.string.nav_short_dashboard, R.string.nav_quick_add_expense, { AppIcons.NavDashboard }, { AppIcons.NavDashboardSelected }),
    TRANSACTIONS(TransactionsRoute, R.string.nav_transactions, R.string.nav_short_transactions, R.string.nav_quick_search, { AppIcons.NavTransactions }, { AppIcons.NavTransactionsSelected }),
    ACCOUNTS(AccountsRoute, R.string.nav_accounts, R.string.nav_short_accounts, R.string.accounts_add, { AppIcons.NavAccounts }, { AppIcons.NavAccountsSelected }),
    STATISTICS(StatisticsRoute, R.string.nav_statistics, R.string.nav_short_statistics, R.string.range_title, { AppIcons.NavStatistics }, { AppIcons.NavStatisticsSelected }),
}
