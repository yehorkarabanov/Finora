package com.yehor.finora.ui.navigation.entries

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.navigation3.runtime.EntryProviderScope
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.accounts.AccountDetailScreen
import com.yehor.finora.ui.accounts.AccountDetailViewModel
import com.yehor.finora.ui.accounts.AccountEditScreen
import com.yehor.finora.ui.accounts.AccountEditViewModel
import com.yehor.finora.ui.accounts.AccountsScreen
import com.yehor.finora.ui.common.AddOperationActions
import com.yehor.finora.ui.guide.GuidedPage
import com.yehor.finora.ui.navigation.AccountAnalytics
import com.yehor.finora.ui.navigation.AccountDetail
import com.yehor.finora.ui.navigation.AccountEdit
import com.yehor.finora.ui.navigation.AccountNew
import com.yehor.finora.ui.navigation.AccountsRoute
import com.yehor.finora.ui.navigation.Data
import com.yehor.finora.ui.navigation.FinoraNavigator
import com.yehor.finora.ui.navigation.FinoraRoute
import com.yehor.finora.ui.navigation.ResettableTab
import com.yehor.finora.ui.navigation.Tab
import com.yehor.finora.ui.navigation.TabReselectEffect
import com.yehor.finora.ui.navigation.TabSnapshot
import com.yehor.finora.ui.navigation.TransactionNew
import com.yehor.finora.ui.navigation.TransactionsPreset
import com.yehor.finora.ui.navigation.editRoute
import com.yehor.finora.ui.navigation.forAccount
import com.yehor.finora.ui.navigation.keyedViewModel
import com.yehor.finora.ui.navigation.rememberNavigate
import com.yehor.finora.ui.operations.EditorMode

fun EntryProviderScope<FinoraRoute>.accountsEntries(navigator: FinoraNavigator, onTabReset: (ResettableTab, TabSnapshot) -> Unit) {
    entry<AccountsRoute> {
        val navigate = rememberNavigate(navigator)
        val listState = rememberLazyListState()
        // Nothing to reset here (no filters): a re-tap only scrolls to the top.
        TabReselectEffect(Tab.ACCOUNTS, navigator, listState, resettable = null, onSnapshot = onTabReset)
        GuidedPage(GuideTopic.ACCOUNTS, navigate) {
            AccountsScreen(
                onOpen = { navigate(AccountDetail(it)) },
                onAdd = { navigate(AccountNew) },
                onAddTransfer = { navigate(TransactionNew(EditorMode.TRANSFER)) },
                onRestoreBackup = { navigate(Data) },
                tabVisit = navigator.tabVisit,
                listState = listState,
            )
        }
    }
    entry<AccountNew> { key ->
        AccountEditScreen(
            onBack = navigator::goBack,
            viewModel = keyedViewModel<AccountEditViewModel.Factory, _, _>(key),
        )
    }
    entry<AccountDetail> { key ->
        val navigate = rememberNavigate(navigator)
        val add = AddOperationActions.of(navigate, sourceAccountId = key.id)
        GuidedPage(GuideTopic.DEBTS, navigate) {
            AccountDetailScreen(
                onBack = navigator::goBack,
                onEdit = { navigate(AccountEdit(it)) },
                onTransfer = { add.onTransfer() },
                onAddExpense = { add.onExpense() },
                onAddIncome = { add.onIncome() },
                onOpenTransaction = { navigate(it.editRoute()) },
                onShowAllTransactions = { navigate(TransactionsPreset.forAccount(it)) },
                onOpenStatistics = { navigate(AccountAnalytics(it)) },
                viewModel = keyedViewModel<AccountDetailViewModel.Factory, _, _>(key),
            )
        }
    }
    entry<AccountEdit> { key ->
        AccountEditScreen(
            onBack = navigator::goBack,
            viewModel = keyedViewModel<AccountEditViewModel.Factory, _, _>(key),
        )
    }
}
