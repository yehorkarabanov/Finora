package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.navigation.BarAction
import com.yehor.finora.designsystem.component.navigation.FinoraNavBar
import com.yehor.finora.designsystem.component.navigation.NavBarItem
import com.yehor.finora.designsystem.component.navigation.rememberBarState
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.BarLook
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

/** The tabs of the app. */
@Composable
internal fun catalogTabs() = listOf(
    NavBarItem("Home", "Dashboard", AppIcons.NavDashboard, AppIcons.NavDashboardSelected),
    NavBarItem("History", "Transactions", AppIcons.NavTransactions, AppIcons.NavTransactionsSelected),
    NavBarItem("Accounts", "Accounts", AppIcons.NavAccounts, AppIcons.NavAccountsSelected),
    NavBarItem("Stats", "Statistics", AppIcons.NavStatistics, AppIcons.NavStatisticsSelected),
)

/** What only a capsule does: folded while a list is scrolled, and grown into the menu of a held tab. */
@Composable
internal fun CatalogCapsule() {
    if (LocalFinoraStyle.current.bar !is BarLook.Capsule) return
    val folded = rememberBarState()
    LaunchedEffect(folded) { folded.fold.connection.onPostScroll(Offset(0f, -1_000f), Offset.Zero, NestedScrollSource.UserInput) }
    FinoraNavBar(catalogTabs(), 1, {}, state = folded)

    HeldBar(
        picked = 0,
        listOf(
            BarAction("Expense", AppIcons.Expense) {},
            BarAction("Income", AppIcons.Income, hint = "A second line") {},
            BarAction("Transfer", AppIcons.Transfer, enabled = false) {},
        ),
    )
    HeldBar(
        picked = 1,
        listOf(
            BarAction("Expense", AppIcons.Expense, beside = true) {},
            BarAction("Income", AppIcons.Income, beside = true) {},
            BarAction("Transfer", AppIcons.Transfer, beside = true) {},
            BarAction("Recurring", AppIcons.Calendar, beside = true) {},
            BarAction("Search", AppIcons.Search) {},
        ),
    )
}

@Composable
private fun HeldBar(picked: Int, actions: List<BarAction>) {
    val held = rememberBarState()
    LaunchedEffect(Unit) {
        held.hold.begin(1)
        held.hold.picked = picked
    }
    Box(Modifier.fillMaxWidth().height(280.dp), contentAlignment = Alignment.BottomCenter) {
        FinoraNavBar(catalogTabs().mapIndexed { index, item -> if (index == 1) item.copy(actions = actions) else item }, 0, {}, state = held)
    }
}
