package com.yehor.finora.ui.navigation.entries

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.result.ResultEffect
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.ui.common.AddOperationActions
import com.yehor.finora.ui.navigation.CategoryNew
import com.yehor.finora.ui.navigation.DataCsv
import com.yehor.finora.ui.navigation.EditorArgs
import com.yehor.finora.ui.navigation.FinoraNavigator
import com.yehor.finora.ui.navigation.FinoraRoute
import com.yehor.finora.ui.navigation.RecurringDetail
import com.yehor.finora.ui.navigation.TransactionEdit
import com.yehor.finora.ui.navigation.TransactionNew
import com.yehor.finora.ui.navigation.TransactionsPreset
import com.yehor.finora.ui.navigation.TransactionsRoute
import com.yehor.finora.ui.navigation.editRoute
import com.yehor.finora.ui.navigation.initialFilter
import com.yehor.finora.ui.navigation.keyedViewModel
import com.yehor.finora.ui.navigation.of
import com.yehor.finora.ui.navigation.rememberNavigate
import com.yehor.finora.ui.navigation.toEditorArgs
import com.yehor.finora.ui.operations.TransactionEditScreen
import com.yehor.finora.ui.operations.TransactionEditViewModel
import com.yehor.finora.ui.operations.TransactionsScreen
import com.yehor.finora.ui.operations.TransactionsViewModel
import com.yehor.finora.ui.operations.TransferEditViewModel

fun EntryProviderScope<FinoraRoute>.transactionsEntries(navigator: FinoraNavigator) {
    entry<TransactionsRoute> { TransactionsEntry(navigator, TransactionFilter(), onBack = null) }
    entry<TransactionsPreset> { key -> TransactionsEntry(navigator, key.initialFilter(), onBack = navigator::goBack) }
    entry<TransactionNew> { key -> TransactionFormEntry(navigator, key.toEditorArgs(), isEdit = false) }
    entry<TransactionEdit> { key -> TransactionFormEntry(navigator, key.toEditorArgs(), isEdit = true) }
}

/** The Transactions screen: the tab root (empty filter, no back) or a preset sub-screen. */
@Composable
private fun TransactionsEntry(navigator: FinoraNavigator, initialFilter: TransactionFilter, onBack: (() -> Unit)?) {
    val navigate = rememberNavigate(navigator)
    val add = AddOperationActions.of(navigate)
    TransactionsScreen(
        onAddExpense = add.onExpense,
        onAddIncome = add.onIncome,
        onAddTransfer = add.onTransfer,
        onOpenTransaction = { navigate(it.editRoute()) },
        onExportCsv = { navigate(DataCsv.of(it)) },
        onBack = onBack,
        viewModel = keyedViewModel<TransactionsViewModel.Factory, _, _>(initialFilter),
    )
}

/** The transaction form; it takes back a category created from its picker. */
@Composable
private fun TransactionFormEntry(navigator: FinoraNavigator, args: EditorArgs, isEdit: Boolean) {
    val navigate = rememberNavigate(navigator)
    val viewModel = keyedViewModel<TransactionEditViewModel.Factory, _, _>(args)
    val transferViewModel = keyedViewModel<TransferEditViewModel.Factory, _, _>(args)
    ResultEffect<CreatedCategory> { created ->
        viewModel.onCategoryCreated(created.id)
        transferViewModel.onCategoryCreated(created.id)
    }
    TransactionEditScreen(
        onBack = navigator::goBack,
        onDuplicate = if (isEdit) {
            { id, mode -> navigator.replaceTop(TransactionNew(kind = mode, duplicateOf = id)) }
        } else {
            null
        },
        onNavigateCreateCategory = { type -> navigate(CategoryNew(CategoryType.valueOf(type), returnResult = true)) },
        onOpenSchedule = if (isEdit) ({ id -> navigate(RecurringDetail(id)) }) else null,
        viewModel = viewModel,
        transferViewModel = transferViewModel,
    )
}
