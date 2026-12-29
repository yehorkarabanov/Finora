package com.yehor.finora.ui.operations

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogWindowProvider
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.FinoraSnackbarHost
import com.yehor.finora.designsystem.component.sheet.DetailsSheet
import com.yehor.finora.designsystem.component.sheet.SheetScrim
import com.yehor.finora.designsystem.component.sheet.rememberSheetDragState
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.ui.common.DiscardChangesAlert
import com.yehor.finora.ui.common.rememberCloseGuard
import kotlinx.coroutines.launch

/**
 * Close-with-animation for an entry the dialog scene would otherwise remove at once: [dismiss] runs the exit
 * transition of [visible], and only when it has settled hidden does [onDismissed] (`goBack`) run, exactly once.
 * Repeated dismiss requests (a second scrim tap, a scrim tap after Save) are ignored.
 */
@Stable
internal class AnimatedDismiss(private val onDismissed: () -> Unit) {
    /** Drives the overlay's AnimatedVisibility: starts hidden with the target visible, so the enter plays. */
    val visible = MutableTransitionState(false).apply { targetState = true }
    private var requested = false
    private var fired = false

    fun dismiss() {
        if (requested) return
        requested = true
        visible.targetState = false
    }

    /** Call when [visible] may have settled; fires [onDismissed] once, and only after [dismiss]. */
    fun onTransitionSettled() {
        if (!requested || fired) return
        if (visible.isIdle && !visible.currentState) {
            fired = true
            onDismissed()
        }
    }
}

/** An [AnimatedDismiss] that watches its own transition and calls the latest [onDismissed] once it settles hidden. */
@Composable
internal fun rememberAnimatedDismiss(onDismissed: () -> Unit): AnimatedDismiss {
    val latest by rememberUpdatedState(onDismissed)
    val dismiss = remember { AnimatedDismiss { latest() } }
    LaunchedEffect(dismiss) {
        snapshotFlow { dismiss.visible.isIdle && !dismiss.visible.currentState }
            .collect { settledHidden -> if (settledHidden) dismiss.onTransitionSettled() }
    }
    return dismiss
}

/** Opening the keypad stage, closing the entry, the ⋯ Duplicate and the keypad's top bar, shared by both modes. */
private class OverlayActions(
    val enterAmount: () -> Unit,
    /** Keeps the new amount and goes back to the sheet, down to its last row. */
    val acceptAmount: () -> Unit,
    val dismiss: () -> Unit,
    val confirmDismiss: () -> Boolean,
    val duplicate: (() -> Unit)?,
    val topBar: @Composable () -> Unit,
)

/**
 * An existing operation over its source screen, in a full-screen transparent dialog window (`OverlayEntryMetadata`
 * in `ui/navigation`). [EditorStage.DETAILS]: scrim + details sheet with the amount header; scrim, swipe, handle and
 * Back ask the close guard first (unsaved changes show the discard question), then close through [dismiss] (slide
 * down, then `goBack`); save and delete close without asking. [EditorStage.AMOUNT]: the opaque keypad screen;
 * ✕ and Back put the amounts back as they were and return to the sheet. Save in either stage saves everything, except
 * that an amount which leaves a typed share behind goes to the sheet first, where the "Split" row says so;
 * closing after a save is driven only by the view model's `saved` (the controller's `onSaved` is [dismiss]).
 */
@Composable
internal fun EditOverlay(
    controller: EditorController,
    dismiss: AnimatedDismiss,
    onDuplicate: ((Long, EditorMode) -> Unit)?,
    onNavigateCreateCategory: ((String) -> Unit)?,
    onOpenSchedule: ((Long) -> Unit)?,
    viewModel: TransactionEditViewModel,
    transferViewModel: TransferEditViewModel,
) {
    val view = LocalView.current
    SideEffect {
        // The entry draws its own scrim and motion: no platform dim, no window enter/exit animation.
        (view.parent as? DialogWindowProvider)?.window?.apply {
            setDimAmount(0f)
            setWindowAnimations(0)
        }
    }

    // Leaving the sheet, or closing the entry, hides the keyboard of the note field.
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val stage = controller.stage
    val closing = !dismiss.visible.targetState
    LaunchedEffect(stage, closing) {
        if (stage != EditorStage.DETAILS || closing) {
            focusManager.clearFocus(force = true)
            keyboard?.hide()
        }
    }

    val expenseActions = remember(viewModel) { viewModel.formActions() }
    val transferActions = remember(transferViewModel) { transferViewModel.formActions() }
    // The amounts as they were when the keypad opened, so ✕ / Back restore them (also after rotation).
    var snapshot by rememberSaveable(stateSaver = AmountSnapshotSaver) { mutableStateOf<AmountSnapshot?>(null) }
    val enterAmount: () -> Unit = {
        if (controller.stage != EditorStage.AMOUNT) {
            snapshot = if (controller.isTransfer) controller.transferState.amountSnapshot() else controller.state.amountSnapshot()
            controller.stage = EditorStage.AMOUNT
        }
    }
    val cancelAmount: () -> Unit = {
        snapshot?.let { if (controller.isTransfer) it.restore(transferActions) else it.restore(expenseActions) }
        snapshot = null
        // The sheet's header shows the sent side again.
        controller.transferTarget = TransferTarget.SENT
        controller.stage = EditorStage.DETAILS
    }
    val scope = rememberCoroutineScope()
    val guard = rememberCloseGuard()
    // What the discard question is for: Duplicate (true) or closing (false); survives rotation like the question.
    var duplicatePending by rememberSaveable { mutableStateOf(false) }
    val runDuplicate: () -> Unit = {
        onDuplicate?.let { duplicate -> controller.operationId?.let { duplicate(it, controller.mode) } }
    }
    // A clean form duplicates at once; unsaved edits ask first and duplicate on "Don't save".
    val duplicate: (() -> Unit)? = onDuplicate?.let {
        {
            if (guard.request(controller.hasUnsavedChanges)) runDuplicate() else duplicatePending = true
        }
    }
    val requestClose: () -> Boolean = {
        duplicatePending = false
        guard.request(controller.hasUnsavedChanges)
    }
    val actions = OverlayActions(
        enterAmount = enterAmount,
        acceptAmount = {
            snapshot = null
            controller.stage = EditorStage.DETAILS
            scope.launch {
                withFrameNanos { }
                controller.shelfScroll.scrollTo(controller.shelfScroll.maxValue)
            }
        },
        dismiss = dismiss::dismiss,
        confirmDismiss = requestClose,
        duplicate = duplicate,
        topBar = {
            EditorTopBar(
                mode = controller.mode,
                isEdit = true,
                onClose = cancelAmount,
                onModeChange = controller::changeMode,
                onDuplicate = duplicate,
                onDelete = controller::requestDelete,
            )
        },
    )

    BackHandler(enabled = true) {
        if (stageOnBack(controller.stage, isEdit = true) == null) {
            if (requestClose()) dismiss.dismiss()
        } else {
            cancelAmount()
        }
    }

    // One transition for the whole entry; the scrim and the sheet animate through animateEnterExit. The keypad
    // screen has no exit of its own, so a save from it closes at once.
    AnimatedVisibility(visibleState = dismiss.visible, enter = EnterTransition.None, exit = ExitTransition.None) {
        Box(Modifier.fillMaxSize()) {
            if (controller.isTransfer) {
                TransferOverlay(controller, transferActions, actions, onNavigateCreateCategory)
            } else {
                ExpenseIncomeOverlay(controller, expenseActions, actions, onNavigateCreateCategory, onOpenSchedule)
            }
            FinoraSnackbarHost(
                controller.snackbarHostState,
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
            )
        }
    }

    if (controller.isTransfer) {
        TransferDialogs(controller.transferState, transferViewModel)
    } else {
        ExpenseIncomeDialogs(controller.state, viewModel)
    }
    DiscardChangesAlert(guard, onDiscard = {
        if (duplicatePending) {
            duplicatePending = false
            runDuplicate()
        } else {
            dismiss.dismiss()
        }
    })
}

@Composable
private fun AnimatedVisibilityScope.ExpenseIncomeOverlay(
    controller: EditorController,
    actions: ExpenseIncomeActions,
    overlay: OverlayActions,
    onNavigateCreateCategory: ((String) -> Unit)?,
    onOpenSchedule: ((Long) -> Unit)?,
) {
    val state = controller.state
    val pickers = rememberExpenseIncomePickerState()
    val ctaLabel = expenseIncomeCtaLabel(state)
    OverlayStages(
        stage = controller.stage,
        onDismiss = overlay.dismiss,
        confirmDismiss = overlay.confirmDismiss,
        scroll = controller.shelfScroll,
        header = {
            DetailsAmountHeader(
                sign = if (state.kind == TransactionKind.INCOME) "+" else FORM_MINUS,
                amountText = state.amountText,
                currencySymbol = state.currency.symbol,
                isError = expenseIncomeAmountError(state) != null,
                caption = expenseIncomeAmountCaption(state),
                onEditAmount = overlay.enterAmount,
                onDuplicate = overlay.duplicate,
                onDelete = controller::requestDelete,
            )
        },
        footer = {
            ExpenseIncomeDetailsFooter(state, ctaLabel, controller::save, controller.addAnother) { controller.addAnother = it }
        },
        body = { ExpenseIncomeDetailsBody(state, actions, pickers, onNavigateCreateCategory, onOpenSchedule) },
        keypadScreen = {
            val caret = rememberAmountCaret(state.amountText)
            val calculator = rememberAmountCalculator()
            KeypadScreen(
                topBar = overlay.topBar,
                amount = { layout -> ExpenseIncomeAmount(state, layout, caret, calculator, actions.onAmountChange, onAccountClick = { pickers.openAccounts(state) }) },
                keypad = { layout -> ExpenseIncomeKeypad(state, actions.onAmountChange, layout, caret, calculator) },
                // A share or part that was typed for the old amount is shown first: nothing says so on this screen.
                ctaLabel = if (state.billNeedsLook) stringResource(R.string.editor_next) else ctaLabel,
                ctaEnabled = (state.canSave || state.billNeedsLook) && !calculator.hasError,
                onCta = {
                    calculator.close()
                    if (state.billNeedsLook) overlay.acceptAmount() else controller.save()
                },
            )
        },
    )
    ExpenseIncomePickers(state, actions, pickers, onNavigateCreateCategory)
}

@Composable
private fun AnimatedVisibilityScope.TransferOverlay(
    controller: EditorController,
    actions: TransferFormActions,
    overlay: OverlayActions,
    onNavigateCreateCategory: ((String) -> Unit)?,
) {
    val state = controller.transferState
    val target = controller.transferTarget
    val onTargetChange: (TransferTarget) -> Unit = { controller.transferTarget = it }
    val pickers = rememberTransferPickerState()
    OverlayStages(
        stage = controller.stage,
        onDismiss = overlay.dismiss,
        confirmDismiss = overlay.confirmDismiss,
        scroll = controller.shelfScroll,
        header = {
            // The header shows the sent side, so "Edit amount" edits it.
            DetailsAmountHeader(
                sign = FORM_MINUS,
                amountText = state.sentText,
                currencySymbol = state.sentCurrency().symbol,
                isError = transferAmountError(state, sent = true, editingSent = target == TransferTarget.SENT) != null,
                onEditAmount = {
                    controller.transferTarget = TransferTarget.SENT
                    overlay.enterAmount()
                },
                onDuplicate = overlay.duplicate,
                onDelete = controller::requestDelete,
            )
        },
        footer = { TransferDetailsFooter(state, controller::save) },
        body = {
            TransferDetailsBody(
                state = state,
                target = target,
                onTargetChange = onTargetChange,
                // "They receive" and "Different amount" open the keypad on the received side.
                onStageChange = { if (it == EditorStage.AMOUNT) overlay.enterAmount() },
                actions = actions,
                pickers = pickers,
                onNavigateCreateCategory = onNavigateCreateCategory,
            )
        },
        keypadScreen = {
            // One caret per side: switching sides starts at the end of the other amount.
            val caret = rememberAmountCaret(state.textFor(target), target)
            val calculator = rememberAmountCalculator(target)
            KeypadScreen(
                topBar = overlay.topBar,
                amount = { layout ->
                    TransferAmount(state, target, onTargetChange, layout, caret, calculator, actions, onAccountClick = { pickers.side = it })
                },
                keypad = { layout -> TransferKeypad(state, target, actions, layout, caret, calculator) },
                ctaLabel = transferCtaLabel(TransferFormLogic.blocker(state.errors)),
                ctaEnabled = state.canSave && !calculator.hasError,
                onCta = {
                    calculator.close()
                    controller.save()
                },
            )
        },
    )
    TransferPickers(state, actions, pickers, onNavigateCreateCategory)
}

/**
 * [EditorStage.DETAILS]: the scrim fades and the sheet slides up on enter and down on dismiss (reduce motion: a
 * 150ms fade in, an instant close). [EditorStage.AMOUNT]: [keypadScreen].
 */
@Composable
private fun AnimatedVisibilityScope.OverlayStages(
    stage: EditorStage,
    onDismiss: () -> Unit,
    confirmDismiss: () -> Boolean,
    scroll: ScrollState,
    header: @Composable ColumnScope.() -> Unit,
    footer: @Composable ColumnScope.() -> Unit,
    body: @Composable ColumnScope.() -> Unit,
    keypadScreen: @Composable () -> Unit,
) {
    if (stage == EditorStage.AMOUNT) {
        keypadScreen()
    } else {
        val reduceMotion = rememberReduceMotion()
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val drag = rememberSheetDragState()
            SheetScrim(
                onClick = { if (confirmDismiss()) onDismiss() },
                drag = drag,
                modifier = Modifier.animateEnterExit(
                    enter = fadeIn(if (reduceMotion) FinoraMotion.reducedFade() else FinoraMotion.scrimIn()),
                    exit = if (reduceMotion) ExitTransition.None else fadeOut(FinoraMotion.fade()),
                ),
            )
            DetailsSheet(
                onDismiss = onDismiss,
                confirmDismiss = confirmDismiss,
                drag = drag,
                handleLabel = stringResource(R.string.editor_details),
                maxHeight = maxHeight - statusTop - TopBarClearance,
                scroll = scroll,
                header = header,
                footer = footer,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .animateEnterExit(
                        enter = if (reduceMotion) fadeIn(FinoraMotion.reducedFade()) else slideInVertically(
                            FinoraMotion.editorEnter()
                        ) { it },
                        exit = if (reduceMotion) ExitTransition.None else slideOutVertically(
                            FinoraMotion.editorExit()
                        ) { it },
                    ),
                content = body,
            )
        }
    }
}
