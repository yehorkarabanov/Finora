package com.yehor.finora.ui.operations

import androidx.compose.runtime.Composable

/**
 * The editor for a new Expense, Income or Transfer. Two view models back it, both created from the same
 * back-stack entry: [TransactionEditViewModel] (Expense/Income) and [TransferEditViewModel] (Transfer).
 * The screen shows the one that matches the current tab and carries typed values over when the tab changes
 * (see [EditorController.changeMode]).
 *
 * Layout: a keypad screen ([EditorStage.AMOUNT]) and a details shelf raised over the keypad ([EditorStage.DETAILS]).
 * New operations start on the keypad.
 */
@Composable
fun TransactionCreateScreen(
    onBack: () -> Unit,
    onNavigateCreateCategory: ((String) -> Unit)? = null,
    viewModel: TransactionEditViewModel,
    transferViewModel: TransferEditViewModel,
) {
    val controller = rememberEditorController(
        isEdit = false,
        viewModel = viewModel,
        transferViewModel = transferViewModel,
        onSaved = onBack,
    )
    ScaffoldedEditor(
        controller = controller,
        isEdit = false,
        onBack = onBack,
        onDuplicate = null,
        onNavigateCreateCategory = onNavigateCreateCategory,
        onOpenSchedule = null,
        viewModel = viewModel,
        transferViewModel = transferViewModel,
    )
}
