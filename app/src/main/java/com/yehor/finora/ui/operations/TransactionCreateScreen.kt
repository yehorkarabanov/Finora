package com.yehor.finora.ui.operations

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import com.yehor.finora.ui.common.DiscardChangesAlert
import com.yehor.finora.ui.common.rememberCloseGuard

/**
 * The editor for a new Expense, Income or Transfer. Two view models back it, both created from the same
 * back-stack entry: [TransactionEditViewModel] (Expense/Income) and [TransferEditViewModel] (Transfer).
 * The screen shows the one that matches the current tab and carries typed values over when the tab changes
 * (see [EditorController.changeMode]).
 *
 * Layout: a keypad screen ([EditorStage.AMOUNT]) and a details shelf raised over the keypad ([EditorStage.DETAILS]).
 * New operations start on the keypad, unless a payment from a notification has filled the amount in ([filledIn]).
 */
@Composable
fun TransactionCreateScreen(
    onBack: () -> Unit,
    onNavigateCreateCategory: ((String) -> Unit)? = null,
    viewModel: TransactionEditViewModel,
    transferViewModel: TransferEditViewModel,
    /** After a save, before the form closes. */
    onSaved: () -> Unit = {},
    filledIn: Boolean = false,
) {
    val controller = rememberEditorController(
        isEdit = false,
        viewModel = viewModel,
        transferViewModel = transferViewModel,
        onSaved = {
            onSaved()
            onBack()
        },
        filledIn = filledIn,
    )
    val guard = rememberCloseGuard()
    val requestClose = { if (guard.request(controller.hasUnsavedChanges)) onBack() }
    // Composed before the scaffold's own Back handler (later wins): on DETAILS that one lowers the shelf.
    BackHandler(enabled = controller.stage == EditorStage.AMOUNT) { requestClose() }
    ScaffoldedEditor(
        controller = controller,
        isEdit = false,
        onBack = requestClose,
        onDuplicate = null,
        onNavigateCreateCategory = onNavigateCreateCategory,
        onOpenSchedule = null,
        viewModel = viewModel,
        transferViewModel = transferViewModel,
    )
    DiscardChangesAlert(guard, onDiscard = onBack)
}
