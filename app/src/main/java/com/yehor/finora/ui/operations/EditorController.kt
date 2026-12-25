package com.yehor.finora.ui.operations

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.domain.operation.TransactionKind

/**
 * Screen-level state of the unified editor, shared by [TransactionCreateScreen] and [TransactionEditScreen]:
 * which view model is shown (the mode), the editor stage, the transfer target, the "save and add another"
 * choice, and the save/delete wiring to the two view models.
 */
@Stable
internal class EditorController(
    private val isEdit: Boolean,
    private val viewModel: TransactionEditViewModel,
    private val transferViewModel: TransferEditViewModel,
    stateHolder: State<TransactionEditUiState>,
    transferStateHolder: State<TransferEditUiState>,
    transferSelectedHolder: MutableState<Boolean>,
    stageHolder: MutableState<EditorStage>,
    transferTargetHolder: MutableState<TransferTarget>,
    addAnotherHolder: MutableState<Boolean>,
    val shelfScroll: ScrollState,
    val snackbarHostState: SnackbarHostState,
) {
    val state: TransactionEditUiState by stateHolder
    val transferState: TransferEditUiState by transferStateHolder
    private var transferSelected: Boolean by transferSelectedHolder

    var stage: EditorStage by stageHolder
    var transferTarget: TransferTarget by transferTargetHolder
    // The view models do not persist the "save and another" choice, so it lives for this editor session.
    var addAnother: Boolean by addAnotherHolder

    // Expense/Income is derived from the loaded kind (an edited income opens with an unspecific route argument).
    val mode: EditorMode
        get() = when {
            transferSelected -> EditorMode.TRANSFER
            state.kind == TransactionKind.INCOME -> EditorMode.INCOME
            else -> EditorMode.EXPENSE
        }
    val isTransfer: Boolean get() = mode == EditorMode.TRANSFER

    /** The operation being edited; null for a new one. */
    val operationId: Long?
        get() = if (!isEdit) null else if (isTransfer) transferState.operationId else state.operationId

    /**
     * Whether closing would lose something: changes a save of the current tab would write, or a person typed on the
     * other tab who does not exist yet.
     */
    val hasUnsavedChanges: Boolean
        get() = if (isTransfer) {
            transferState.hasUnsavedChanges || state.newDebts.isNotEmpty()
        } else {
            state.hasUnsavedChanges || transferState.newDebts.any { it.id !in state.storedDebts }
        }

    /**
     * Switches the tab. The other tab's amount is only taken when this one's is empty; with [carryAmount] (the keypad
     * calculator is open and moves along) the amount always follows, so the open expression and the amount match.
     */
    fun changeMode(new: EditorMode, carryAmount: Boolean = false) {
        if (isEdit || new == mode) return
        val leavingTransfer = isTransfer
        val carried = if (leavingTransfer) transferState.sentText else state.amountText
        when {
            new == EditorMode.TRANSFER -> {
                transferViewModel.onDebtsStored(state.storedDebts)
                // Decided before the prefill, which itself makes the transfer tab differ from its baseline.
                val rebase = rebaseOnSwitch(state.hasUnsavedChanges, transferState.hasUnsavedChanges)
                transferViewModel.prefill(
                    amountText = state.amountText,
                    accountId = state.selectedAccountId,
                    date = state.date.takeIf { state.dateTouched },
                    time = state.time.takeIf { state.dateTouched },
                    description = state.description,
                    rebase = rebase,
                    newDebts = state.newDebts,
                )
                transferTarget = TransferTarget.SENT
                transferSelected = true
            }
            isTransfer -> {
                val rebase = rebaseOnSwitch(transferState.hasUnsavedChanges, state.hasUnsavedChanges)
                viewModel.onKindChange(if (new == EditorMode.INCOME) TransactionKind.INCOME else TransactionKind.EXPENSE)
                viewModel.prefill(
                    amountText = transferState.sentText,
                    accountId = transferState.sourceAccountId,
                    date = transferState.date.takeIf { transferState.dateTouched },
                    time = transferState.time.takeIf { transferState.dateTouched },
                    description = transferState.description,
                    rebase = rebase,
                    newDebts = transferState.newDebts,
                )
                transferSelected = false
            }
            else -> viewModel.onKindChange(if (new == EditorMode.INCOME) TransactionKind.INCOME else TransactionKind.EXPENSE)
        }
        if (carryAmount && leavingTransfer != isTransfer) {
            if (isTransfer) transferViewModel.onSentChange(carried) else viewModel.onAmountChange(carried)
        }
    }

    fun save() {
        if (isTransfer) transferViewModel.save() else viewModel.save(createAnother = addAnother && !isEdit)
    }

    fun requestDelete() {
        if (isTransfer) transferViewModel.onDeleteRequest() else viewModel.onDeleteRequest()
    }
}

/**
 * Creates the [EditorController] and runs the editor's screen-level effects. [isEdit] comes from the navigation
 * entry, not from loaded state. [onSaved] is called after a save or a confirmed delete; only saves buzz.
 * "Save and add another" does not call it: it shows a snackbar and returns to the keypad.
 */
@Composable
internal fun rememberEditorController(
    isEdit: Boolean,
    viewModel: TransactionEditViewModel,
    transferViewModel: TransferEditViewModel,
    onSaved: () -> Unit,
    filledIn: Boolean = false,
): EditorController {
    val stateHolder = viewModel.state.collectAsStateWithLifecycle()
    val transferStateHolder = transferViewModel.state.collectAsStateWithLifecycle()
    val transferSelectedHolder = rememberSaveable { mutableStateOf(viewModel.initialMode == EditorMode.TRANSFER) }
    val stageHolder = rememberSaveable { mutableStateOf(initialStage(isEdit, filledIn)) }
    val transferTargetHolder = rememberSaveable { mutableStateOf(TransferTarget.SENT) }
    val addAnotherHolder = rememberSaveable { mutableStateOf(false) }
    val shelfScroll = rememberScrollState()
    val snackbarHostState = remember { SnackbarHostState() }
    val controller = remember(
        isEdit, viewModel, transferViewModel, stateHolder, transferStateHolder,
        transferSelectedHolder, stageHolder, transferTargetHolder, addAnotherHolder, shelfScroll,
    ) {
        EditorController(
            isEdit = isEdit,
            viewModel = viewModel,
            transferViewModel = transferViewModel,
            stateHolder = stateHolder,
            transferStateHolder = transferStateHolder,
            transferSelectedHolder = transferSelectedHolder,
            stageHolder = stageHolder,
            transferTargetHolder = transferTargetHolder,
            addAnotherHolder = addAnotherHolder,
            shelfScroll = shelfScroll,
            snackbarHostState = snackbarHostState,
        )
    }

    val state = controller.state
    val transferState = controller.transferState
    val haptics = LocalHapticFeedback.current
    // Both view models also set `saved` after a delete; remember that the delete dialog was up so only real saves buzz.
    var deleteRequested by remember { mutableStateOf(false) }
    val confirmingDelete = state.showDeleteConfirm || transferState.showDeleteConfirm
    LaunchedEffect(confirmingDelete, state.saved, transferState.saved) {
        val saved = state.saved || transferState.saved
        when {
            confirmingDelete -> deleteRequested = true
            saved -> {
                if (!deleteRequested) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onSaved()
            }
            else -> deleteRequested = false
        }
    }

    val savedAnotherMessage = stringResource(R.string.transaction_form_saved_another)
    // Remembered so a configuration change does not replay the confirmation or drop the shelf again.
    var handledSavedAnother by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(state.savedAnotherCount) {
        if (state.savedAnotherCount > 0 && state.savedAnotherCount != handledSavedAnother) {
            handledSavedAnother = state.savedAnotherCount
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            // Ready for the next entry: back to the keypad.
            controller.stage = EditorStage.AMOUNT
            shelfScroll.scrollTo(0)
            snackbarHostState.showSnackbar(savedAnotherMessage)
        }
    }

    return controller
}
