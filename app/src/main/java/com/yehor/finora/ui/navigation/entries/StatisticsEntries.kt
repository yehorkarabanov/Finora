package com.yehor.finora.ui.navigation.entries

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.EntryProviderScope
import com.yehor.finora.ui.analytics.AccountAnalyticsScreen
import com.yehor.finora.ui.analytics.AccountAnalyticsViewModel
import com.yehor.finora.ui.analytics.StatisticsActions
import com.yehor.finora.ui.analytics.StatisticsScreen
import com.yehor.finora.ui.analytics.StatisticsViewModel
import com.yehor.finora.ui.analytics.StatsTab
import com.yehor.finora.ui.navigation.AccountAnalytics
import com.yehor.finora.ui.navigation.FinoraNavigator
import com.yehor.finora.ui.navigation.FinoraRoute
import com.yehor.finora.ui.navigation.StatisticsPreset
import com.yehor.finora.ui.navigation.StatisticsRoute
import com.yehor.finora.ui.navigation.TransactionsPreset
import com.yehor.finora.ui.navigation.editRoute
import com.yehor.finora.ui.navigation.keyedViewModel
import com.yehor.finora.ui.navigation.of
import com.yehor.finora.ui.navigation.rememberNavigate

fun EntryProviderScope<FinoraRoute>.statisticsEntries(navigator: FinoraNavigator) {
    entry<StatisticsRoute> { StatisticsEntry(navigator, StatisticsPreset(StatsTab.EXPENSES), onBack = null) }
    entry<StatisticsPreset> { key -> StatisticsEntry(navigator, key, onBack = navigator::goBack) }
    entry<AccountAnalytics> { key ->
        val navigate = rememberNavigate(navigator)
        AccountAnalyticsScreen(
            onBack = navigator::goBack,
            onOpenTransaction = { navigate(it.editRoute()) },
            onShowAll = { navigate(TransactionsPreset.of(it)) },
            viewModel = keyedViewModel<AccountAnalyticsViewModel.Factory, _, _>(key),
        )
    }
}

/** The Statistics screen: the tab root (no back) or a preset sub-screen; [start] gives its start values. */
@Composable
private fun StatisticsEntry(navigator: FinoraNavigator, start: StatisticsPreset, onBack: (() -> Unit)?) {
    val navigate = rememberNavigate(navigator)
    val viewModel = keyedViewModel<StatisticsViewModel.Factory, _, _>(start)
    StatisticsScreen(
        StatisticsActions(
            onOpenTransactions = { navigate(TransactionsPreset.of(it)) },
            onOpenAccountAnalytics = { navigate(AccountAnalytics(it, viewModel.periodKey())) },
            onOpenTransaction = { navigate(it.editRoute()) },
        ),
        viewModel = viewModel,
        onBack = onBack,
    )
}
