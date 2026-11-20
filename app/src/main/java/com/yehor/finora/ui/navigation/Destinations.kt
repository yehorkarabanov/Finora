package com.yehor.finora.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.toRoute
import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import kotlin.reflect.KClass

/** SavedStateHandle key (on the editor back-stack entry) carrying the id of a category created from the picker. */
const val CREATED_CATEGORY_ID_KEY = "created_category_id"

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

/**
 * The keys that highlight each tab: its root and the screens nested under it, as the string routes
 * did by prefix. "More" screens belong to no tab (More is a sheet, not a tab).
 */
private val TAB_MEMBERS: Map<Tab, List<KClass<out FinoraRoute>>> = mapOf(
    Tab.DASHBOARD to listOf(DashboardRoute::class),
    Tab.TRANSACTIONS to listOf(
        TransactionsRoute::class,
        TransactionsPreset::class,
        TransactionNew::class,
        TransactionEdit::class,
    ),
    Tab.ACCOUNTS to listOf(AccountsRoute::class, AccountNew::class, AccountDetail::class, AccountEdit::class),
    Tab.STATISTICS to listOf(StatisticsRoute::class, StatisticsPreset::class, AccountAnalytics::class),
)

/** The tab to highlight for [destination], or null (e.g. "More" screens). */
fun tabFor(destination: NavDestination?): Tab? = destination?.let { dest ->
    Tab.entries.firstOrNull { tab -> TAB_MEMBERS.getValue(tab).any { dest.hasRoute(it) } }
}

private inline fun <reified K : FinoraRoute> decoder(): Pair<KClass<K>, (NavBackStackEntry) -> K> =
    K::class to { entry -> entry.toRoute<K>() }

/** Every key registered in the Nav 2 graph, with how to read it back from a back-stack entry. */
private val DECODERS: List<Pair<KClass<out FinoraRoute>, (NavBackStackEntry) -> FinoraRoute>> = listOf(
    decoder<DashboardRoute>(),
    decoder<TransactionsRoute>(),
    decoder<AccountsRoute>(),
    decoder<StatisticsRoute>(),
    decoder<TransactionsPreset>(),
    decoder<StatisticsPreset>(),
    decoder<TransactionNew>(),
    decoder<TransactionEdit>(),
    decoder<AccountNew>(),
    decoder<AccountDetail>(),
    decoder<AccountEdit>(),
    decoder<AccountAnalytics>(),
    decoder<Categories>(),
    decoder<CategoryNew>(),
    decoder<CategoryEdit>(),
    decoder<Tags>(),
    decoder<Recurring>(),
    decoder<RecurringNew>(),
    decoder<RecurringDetail>(),
    decoder<RecurringEdit>(),
    decoder<Settings>(),
    decoder<Data>(),
    decoder<DataCsv>(),
)

/** The key this entry was opened with, or null for an entry outside the graph's keys. */
fun NavBackStackEntry.finoraRoute(): FinoraRoute? =
    DECODERS.firstNotNullOfOrNull { (type, decode) -> if (destination.hasRoute(type)) decode(this) else null }
