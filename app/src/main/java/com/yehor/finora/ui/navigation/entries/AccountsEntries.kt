package com.yehor.finora.ui.navigation.entries

import androidx.navigation3.runtime.EntryProviderScope
import com.yehor.finora.ui.accounts.AccountDetailScreen
import com.yehor.finora.ui.accounts.AccountDetailViewModel
import com.yehor.finora.ui.accounts.AccountEditScreen
import com.yehor.finora.ui.accounts.AccountEditViewModel
import com.yehor.finora.ui.accounts.AccountsScreen
import com.yehor.finora.ui.common.AddOperationActions
import com.yehor.finora.ui.navigation.AccountAnalytics
import com.yehor.finora.ui.navigation.AccountDetail
import com.yehor.finora.ui.navigation.AccountEdit
import com.yehor.finora.ui.navigation.AccountNew
import com.yehor.finora.ui.navigation.AccountsRoute
import com.yehor.finora.ui.navigation.FinoraNavigator
import com.yehor.finora.ui.navigation.FinoraRoute
import com.yehor.finora.ui.navigation.TransactionNew
import com.yehor.finora.ui.navigation.TransactionsPreset
import com.yehor.finora.ui.navigation.editRoute
import com.yehor.finora.ui.navigation.forAccount
import com.yehor.finora.ui.navigation.keyedViewModel
import com.yehor.finora.ui.navigation.rememberNavigate
import com.yehor.finora.ui.operations.EditorMode

fun EntryProviderScope<FinoraRoute>.accountsEntries(navigator: FinoraNavigator) {
    entry<AccountsRoute> {
        val navigate = rememberNavigate(navigator)
        AccountsScreen(
            onOpen = { navigate(AccountDetail(it)) },
            onAdd = { navigate(AccountNew) },
            onAddTransfer = { navigate(TransactionNew(EditorMode.TRANSFER)) },
        )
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
    entry<AccountEdit> { key ->
        AccountEditScreen(
            onBack = navigator::goBack,
            viewModel = keyedViewModel<AccountEditViewModel.Factory, _, _>(key),
        )
    }
}
