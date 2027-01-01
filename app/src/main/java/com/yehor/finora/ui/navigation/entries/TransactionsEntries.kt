package com.yehor.finora.ui.navigation.entries

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.result.ResultEffect
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.ui.common.AddOperationActions
import com.yehor.finora.ui.guide.GuidedPage
import com.yehor.finora.ui.navigation.CategoryNew
import com.yehor.finora.ui.navigation.DataCsv
import com.yehor.finora.ui.navigation.EditorArgs
import com.yehor.finora.ui.navigation.FinoraNavigator
import com.yehor.finora.ui.navigation.FinoraRoute
import com.yehor.finora.ui.navigation.OverlayEntryMetadata
import com.yehor.finora.ui.navigation.RecurringDetail
import com.yehor.finora.ui.navigation.ResettableTab
import com.yehor.finora.ui.navigation.Tab
import com.yehor.finora.ui.navigation.TabReselectEffect
import com.yehor.finora.ui.navigation.TabSnapshot
import com.yehor.finora.ui.navigation.TransactionEdit
import com.yehor.finora.ui.navigation.TransactionNew
import com.yehor.finora.ui.navigation.TransactionsPreset
import com.yehor.finora.ui.navigation.TransactionsRoute
import com.yehor.finora.ui.navigation.editRoute
import com.yehor.finora.ui.navigation.initialFilter
import com.yehor.finora.ui.navigation.keyedViewModel
import com.yehor.finora.ui.navigation.of
import com.yehor.finora.ui.navigation.rememberNavigate
import com.yehor.finora.ui.navigation.repeatLastRoute
import com.yehor.finora.ui.navigation.toEditorArgs
import com.yehor.finora.ui.operations.TransactionCreateScreen
import com.yehor.finora.ui.operations.TransactionEditScreen
import com.yehor.finora.ui.operations.TransactionEditViewModel
import com.yehor.finora.ui.operations.TransactionsScreen
import com.yehor.finora.ui.operations.TransactionsViewModel
import com.yehor.finora.ui.operations.TransferEditViewModel
import com.yehor.finora.ui.payments.PaymentSuggestionsViewModel

fun EntryProviderScope<FinoraRoute>.transactionsEntries(navigator: FinoraNavigator, onTabReset: (ResettableTab, TabSnapshot) -> Unit) {
    entry<TransactionsRoute> { TransactionsEntry(navigator, TransactionFilter(), onBack = null, onTabReset = onTabReset) }
    entry<TransactionsPreset> { key -> TransactionsEntry(navigator, key.initialFilter(), onBack = navigator::goBack) }
    entry<TransactionNew> { key -> TransactionFormEntry(navigator, key.toEditorArgs(), isEdit = false) }
    // An existing operation opens as a details overlay over the screen it was tapped on.
    entry<TransactionEdit>(metadata = OverlayEntryMetadata) { key ->
        TransactionFormEntry(navigator, key.toEditorArgs(), isEdit = true)
    }
}

/** The Transactions screen: the tab root (empty filter, no back) or a preset sub-screen. */
@Composable
private fun TransactionsEntry(
    navigator: FinoraNavigator,
    initialFilter: TransactionFilter,
    onBack: (() -> Unit)?,
    onTabReset: ((ResettableTab, TabSnapshot) -> Unit)? = null,
) {
    val navigate = rememberNavigate(navigator)
    val add = AddOperationActions.of(navigate)
    val viewModel = keyedViewModel<TransactionsViewModel.Factory, _, _>(initialFilter)
    val listState = rememberLazyListState()
    // Only the tab root resets on a re-tap; a preset sub-screen is not the default state of the tab.
    if (onTabReset != null) TabReselectEffect(Tab.TRANSACTIONS, navigator, listState, viewModel, onTabReset)
    GuidedPage(GuideTopic.HISTORY, navigate) {
        TransactionsScreen(
            onAddExpense = add.onExpense,
            onAddIncome = add.onIncome,
            onAddTransfer = add.onTransfer,
            onAddRecurring = add.onRecurring,
            onRepeat = { navigate(repeatLastRoute(it)) },
            onOpenTransaction = { navigate(it.editRoute()) },
            onExportCsv = { navigate(DataCsv.of(it)) },
            onBack = onBack,
            viewModel = viewModel,
            listState = listState,
            quickSearchEvents = if (onTabReset != null) navigator.quickActionEvents(Tab.TRANSACTIONS) else null,
        )
    }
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
    val onNavigateCreateCategory: (String) -> Unit =
        { type -> navigate(CategoryNew(CategoryType.valueOf(type), returnResult = true)) }
    if (isEdit) {
        TransactionEditScreen(
            onBack = navigator::goBack,
            onDuplicate = { id, mode -> navigator.replaceTop(TransactionNew(kind = mode, duplicateOf = id)) },
            onNavigateCreateCategory = onNavigateCreateCategory,
            onOpenSchedule = { id -> navigate(RecurringDetail(id)) },
            viewModel = viewModel,
            transferViewModel = transferViewModel,
        )
    } else {
        TransactionCreateScreen(
            onBack = navigator::goBack,
            onNavigateCreateCategory = onNavigateCreateCategory,
            viewModel = viewModel,
            transferViewModel = transferViewModel,
            // The form marks the payment itself; saved as a transfer, it does not know about it.
            onSaved = args.suggestionId?.let { id ->
                val suggestions = hiltViewModel<PaymentSuggestionsViewModel>();
                { suggestions.skip(id) }
            } ?: {},
            filledIn = args.suggestionId != null,
        )
    }
}
