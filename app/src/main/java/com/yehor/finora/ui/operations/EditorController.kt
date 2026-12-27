package com.yehor.finora.ui.operations

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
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
import com.yehor.finora.designsystem.component.receipt.DetailsState
import com.yehor.finora.designsystem.component.receipt.rememberDetailsState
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
    /** Where the details are; a receipt flies away once it is saved. */
    val details: DetailsState = DetailsState(),
    private val handledSavedAnother: IntState = mutableIntStateOf(0),
) {
    val state: TransactionEditUiState by stateHolder
    val transferState: TransferEditUiState by transferStateHolder
    private var transferSelected: Boolean by transferSelectedHolder

    /** Whether something is being saved or was, and the form is not ready for the next entry. Not so after a delete or "Skip". */
    val savingOrSaved: Boolean
        get() = viewModel.saving || transferViewModel.saving || state.savedAnotherCount != handledSavedAnother.intValue

    /** Both forms as they were when the button was pressed. */
    internal var beforeSave: Pair<TransactionEditUiState, TransferEditUiState>? by mutableStateOf(null)

    /** What the forms show: a receipt flies away as it was saved, while the money and the next entry are there already. */
    val shown: TransactionEditUiState get() = shownState(state, beforeSave?.first, savingOrSaved, details.tears)
    val shownTransfer: TransferEditUiState get() = shownState(transferState, beforeSave?.second, savingOrSaved, details.tears)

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

/** What a form shows: from a save until the receipt is gone, the state from before it. A refused save shows the form again. */
internal fun <S> shownState(current: S, before: S?, saving: Boolean, tears: Boolean): S =
    if (tears && saving && before != null) before else current

/**
 * Creates the [EditorController] and runs the editor's screen-level effects. [isEdit] comes from the navigation
 * entry, not from loaded state. [onSaved] is called at once after a save, which also buzzes; [onDone] when the form can
 * close: after a confirmed delete, or once a saved receipt has flown away (`flew`, and nothing of it is left to animate).
 * "Save and add another" calls neither: it shows a snackbar and returns to the keypad.
 */
@Composable
internal fun rememberEditorController(
    isEdit: Boolean,
    viewModel: TransactionEditViewModel,
    transferViewModel: TransferEditViewModel,
    onSaved: () -> Unit,
    onDone: (flew: Boolean) -> Unit,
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
    val details = rememberDetailsState()
    // Remembered so a configuration change does not replay the confirmation or drop the shelf again.
    val handledSavedAnother = rememberSaveable { mutableIntStateOf(0) }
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
            details = details,
            handledSavedAnother = handledSavedAnother,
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
                // A payment that was skipped closes the form too, with nothing saved.
                val flies = controller.savingOrSaved && details.tears
                if (!deleteRequested) {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onSaved()
                }
                if (flies) details.tearOff()
                onDone(flies)
            }
            else -> deleteRequested = false
        }
    }

    val savedAnotherMessage = stringResource(R.string.transaction_form_saved_another)
    SideEffect { if (!controller.savingOrSaved) controller.beforeSave = state to transferState }
    LaunchedEffect(state.savedAnotherCount) {
        if (state.savedAnotherCount > 0 && state.savedAnotherCount != handledSavedAnother.intValue) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            if (controller.beforeSave != null) details.tearOff()
            handledSavedAnother.intValue = state.savedAnotherCount
            // Ready for the next entry: back to the keypad.
            controller.stage = EditorStage.AMOUNT
            shelfScroll.scrollTo(0)
            snackbarHostState.showSnackbar(savedAnotherMessage)
        }
    }

    return controller
}
