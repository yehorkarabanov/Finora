package com.yehor.finora.ui.operations

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.dialog.FinoraAlert
import com.yehor.finora.designsystem.component.display.FinoraSnackbarHost
import com.yehor.finora.designsystem.component.receipt.DetailsState
import com.yehor.finora.designsystem.component.receipt.rememberDetailsState
import com.yehor.finora.designsystem.gesture.SwipeDirection
import com.yehor.finora.designsystem.gesture.rememberHorizontalSwipeState
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.BalanceChange
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.ReassignmentDialogInfo
import com.yehor.finora.domain.operation.TransactionDraftError
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.payment.PaymentDraft
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.ui.analytics.signedMoney
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.LocalTime

/**
 * The editor for an existing Expense, Income or Transfer. Two view models back it, both created from the same
 * back-stack entry: [TransactionEditViewModel] (Expense/Income) and [TransferEditViewModel] (Transfer); the
 * screen-level state lives in [EditorController]. New operations use [TransactionCreateScreen].
 *
 * Shown as [EditOverlay] over the source screen: a details sheet ([EditorStage.DETAILS], the start) and an opaque
 * keypad screen ([EditorStage.AMOUNT]). [onBack] runs once, after the sheet has slid away, on a close or a save.
 */
@Composable
fun TransactionEditScreen(
    onBack: () -> Unit,
    onDuplicate: ((Long, EditorMode) -> Unit)? = null,
    onNavigateCreateCategory: ((String) -> Unit)? = null,
    onOpenSchedule: ((Long) -> Unit)? = null,
    viewModel: TransactionEditViewModel,
    transferViewModel: TransferEditViewModel,
) {
    val dismiss = rememberAnimatedDismiss(onDismissed = onBack)
    val controller = rememberEditorController(
        isEdit = true,
        viewModel = viewModel,
        transferViewModel = transferViewModel,
        onSaved = {},
        // The paper has taken the page along: there is nothing left to slide away.
        onDone = { flew -> if (flew) dismiss.now() else dismiss.dismiss() },
    )
    EditOverlay(
        controller = controller,
        dismiss = dismiss,
        onDuplicate = onDuplicate,
        onNavigateCreateCategory = onNavigateCreateCategory,
        onOpenSchedule = onOpenSchedule,
        viewModel = viewModel,
        transferViewModel = transferViewModel,
    )
}

/**
 * The keypad screen + details shelf ([EditorScaffold]) for the controller's current mode, with its dialogs.
 * Used by [TransactionCreateScreen]. It owns the keypad calculator ([calculatorKey]) so an open calculator
 * survives a kind switch. On a new operation a left/right swipe on the keypad screen moves to the neighbouring kind,
 * like a tap on the pill, with the tab-swipe haptic.
 */
@Composable
internal fun ScaffoldedEditor(
    controller: EditorController,
    isEdit: Boolean,
    onBack: () -> Unit,
    onDuplicate: ((Long, EditorMode) -> Unit)?,
    onNavigateCreateCategory: ((String) -> Unit)?,
    onOpenSchedule: ((Long) -> Unit)?,
    viewModel: TransactionEditViewModel,
    transferViewModel: TransferEditViewModel,
) {
    val mode = controller.mode
    // Expense, Income and the sent amount share one calculator; the received amount gets a fresh one per visit.
    val sentCalculator = rememberAmountCalculator()
    val receivedCalculator = rememberAmountCalculator(controller.isTransfer, controller.transferTarget)
    val calculator = when (calculatorKey(controller.isTransfer, controller.transferTarget)) {
        TransferTarget.SENT -> sentCalculator
        TransferTarget.RECEIVED -> receivedCalculator
    }
    val changeMode: (EditorMode) -> Unit = { controller.changeMode(it, carryAmount = sentCalculator.active) }
    val topBar: @Composable () -> Unit = {
        EditorTopBar(
            mode = mode,
            isEdit = isEdit,
            onClose = onBack,
            onModeChange = changeMode,
            onDuplicate = onDuplicate?.let { duplicate ->
                { controller.operationId?.let { duplicate(it, controller.mode) } }
            },
            onDelete = controller::requestDelete,
        )
    }
    val overlay: @Composable () -> Unit = { FinoraSnackbarHost(controller.snackbarHostState) }
    val haptics = LocalHapticFeedback.current
    // Remembered here, above the forms: a swipe to or from Transfer swaps the form, and the new one takes over the lean.
    val swipeState = rememberHorizontalSwipeState()
    val kindSwipe: KindSwipe? = if (isEdit) {
        null
    } else {
        KindSwipe(
            onSwipe = { direction ->
                controller.mode.neighbour(direction)?.let {
                    changeMode(it)
                    haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                }
            },
            hasPrevious = controller.mode.neighbour(SwipeDirection.PREVIOUS) != null,
            hasNext = controller.mode.neighbour(SwipeDirection.NEXT) != null,
            state = swipeState,
        )
    }

    if (controller.isTransfer) {
        val transferState = controller.transferState
        TransferEditor(
            state = controller.shownTransfer,
            target = controller.transferTarget,
            onTargetChange = { controller.transferTarget = it },
            actions = transferViewModel.formActions(),
            calculator = calculator,
            stage = controller.stage,
            onStageChange = { controller.stage = it },
            topBar = topBar,
            onSave = controller::save,
            shelfScroll = controller.shelfScroll,
            onNavigateCreateCategory = onNavigateCreateCategory,
            overlay = overlay,
            kindSwipe = kindSwipe,
            details = controller.details,
        )
        TransferDialogs(transferState, transferViewModel)
    } else {
        val state = controller.state
        ExpenseIncomeEditor(
            state = controller.shown,
            actions = viewModel.formActions(),
            calculator = calculator,
            stage = controller.stage,
            onStageChange = { controller.stage = it },
            topBar = topBar,
            addAnother = controller.addAnother,
            onAddAnotherChange = { controller.addAnother = it },
            onSave = controller::save,
            shelfScroll = controller.shelfScroll,
            onNavigateCreateCategory = onNavigateCreateCategory,
            onOpenSchedule = onOpenSchedule,
            overlay = overlay,
            kindSwipe = kindSwipe,
            details = controller.details,
        )
        ExpenseIncomeDialogs(state, viewModel)
    }
}

// ---------------------------------------------------------------------------
// Expense / Income mode
// ---------------------------------------------------------------------------

internal class ExpenseIncomeActions(
    val onAmountChange: (String) -> Unit = {},
    val onAccountChange: (Long) -> Unit = {},
    val onNewDebt: (name: String, currency: Currency) -> Unit = { _, _ -> },
    val onCategoryChange: (Long?) -> Unit = {},
    val onDateChange: (LocalDate) -> Unit = {},
    val onTimeChange: (LocalTime) -> Unit = {},
    val onDescriptionChange: (String) -> Unit = {},
    val onToggleTag: (Long) -> Unit = {},
    val onAddPendingTag: (String) -> Unit = {},
    val onRemovePendingTag: (String) -> Unit = {},
    val onSplitChange: (SplitDraft?, List<NewDebt>) -> Unit = { _, _ -> },
    val onRemoveSplit: () -> Unit = {},
    val onPaymentChange: (PaymentDraft) -> Unit = {},
    val onSkipSuggestion: () -> Unit = {},
    val onEventChange: (eventId: Long?) -> Unit = {},
)

internal fun TransactionEditViewModel.formActions() = ExpenseIncomeActions(
    onAmountChange = ::onAmountChange,
    onAccountChange = ::onAccountChange,
    onNewDebt = ::onNewDebt,
    onCategoryChange = ::onCategoryChange,
    onDateChange = ::onDateChange,
    onTimeChange = ::onTimeChange,
    onDescriptionChange = ::onDescriptionChange,
    onToggleTag = ::onToggleTag,
    onAddPendingTag = ::onAddPendingTag,
    onRemovePendingTag = ::onRemovePendingTag,
    onSplitChange = ::onSplitChange,
    onRemoveSplit = ::onRemoveSplit,
    onPaymentChange = ::onPaymentChange,
    onSkipSuggestion = ::onSkipSuggestion,
    onEventChange = ::onEventChange,
)

/** Keypad screen + details shelf for Expense and Income, with the pickers that belong to them. */
@Composable
internal fun ExpenseIncomeEditor(
    state: TransactionEditUiState,
    actions: ExpenseIncomeActions,
    calculator: AmountCalculatorState,
    stage: EditorStage,
    onStageChange: (EditorStage) -> Unit,
    topBar: @Composable () -> Unit,
    addAnother: Boolean,
    onAddAnotherChange: (Boolean) -> Unit,
    onSave: () -> Unit,
    shelfScroll: ScrollState,
    onNavigateCreateCategory: ((String) -> Unit)? = null,
    onOpenSchedule: ((Long) -> Unit)? = null,
    overlay: @Composable () -> Unit = {},
    kindSwipe: KindSwipe? = null,
    details: DetailsState = rememberDetailsState(),
) {
    val pickers = rememberExpenseIncomePickerState()
    val caret = rememberAmountCaret(state.amountText)
    val ctaLabel = expenseIncomeCtaLabel(state)

    EditorScaffold(
        stage = stage,
        onStageChange = onStageChange,
        topBar = topBar,
        amount = { layout -> ExpenseIncomeAmount(state, layout, caret, calculator, actions.onAmountChange, onAccountClick = { pickers.openAccounts(state) }) },
        keypad = { layout -> ExpenseIncomeKeypad(state, actions.onAmountChange, layout, caret, calculator) },
        ctaEnabled = !calculator.hasError,
        onBeforeNext = { calculator.close() },
        shelfScroll = shelfScroll,
        shelfContent = {
            ExpenseIncomeDetailsBody(state, actions, pickers, onNavigateCreateCategory, onOpenSchedule, onEditAmount = { onStageChange(EditorStage.AMOUNT) })
        },
        shelfFooter = {
            ExpenseIncomeDetailsFooter(state, ctaLabel, onSave, addAnother, onAddAnotherChange)
        },
        overlay = overlay,
        kindSwipe = kindSwipe,
        details = details,
    )

    ExpenseIncomePickers(state, actions, pickers, onNavigateCreateCategory)
}


/** The amount's validation message, or null. */
@Composable
internal fun expenseIncomeAmountError(state: TransactionEditUiState): String? = amountErrorText(state.errors, state.isOverflow)

/** What is wrong with a typed amount, for every form that checks it with `TransactionDraftValidator`. */
@Composable
internal fun amountErrorText(errors: Set<TransactionDraftError>, isOverflow: Boolean = false): String? = when {
    isOverflow || TransactionDraftError.AMOUNT_OUT_OF_RANGE in errors -> stringResource(R.string.transaction_form_error_amount_range)
    TransactionDraftError.AMOUNT_INVALID in errors -> stringResource(R.string.transaction_form_error_amount_invalid)
    TransactionDraftError.AMOUNT_TOO_PRECISE in errors -> stringResource(R.string.transaction_form_error_amount_precise)
    TransactionDraftError.AMOUNT_NOT_POSITIVE in errors -> stringResource(R.string.transaction_form_error_amount_positive)
    else -> null
}

/** The keypad screen's amount block of an Expense / Income: the big amount, its error and the account pill. */
@Composable
internal fun ExpenseIncomeAmount(
    state: TransactionEditUiState,
    layout: EditorLayout,
    caret: AmountCaret,
    calculator: AmountCalculatorState,
    onAmountChange: (String) -> Unit,
    onAccountClick: () -> Unit,
) {
    val symbols = remember { DecimalFormatSymbols.getInstance() }
    val selectedAccount = state.selectedAccount
    val amountError = calculatorErrorText(calculator) ?: expenseIncomeAmountError(state)
    AmountBlock(
        sign = if (state.kind == TransactionKind.INCOME) "+" else FORM_MINUS,
        amountText = state.amountText,
        currencySymbol = state.currency.symbol,
        symbols = symbols,
        error = amountError,
        maxFontSize = layout.amountMaxFontSize,
        caret = caret,
        calculator = calculator,
        spacing = layout.amountSpacing,
    ) {
        AccountPillRow(!layout.showQuickAmounts, calculator, state.amountText, onAmountChange) { modifier ->
            AccountSelectorPill(selectedAccount, selectedAccount?.let { state.balances[it.id] }, symbols, onClick = onAccountClick, modifier = modifier, several = state.severalPay?.let { severalAccounts(it) })
        }
    }
}

/** Quick amounts (when they fit) and the number pad of an Expense / Income. */
@Composable
internal fun ExpenseIncomeKeypad(
    state: TransactionEditUiState,
    onAmountChange: (String) -> Unit,
    layout: EditorLayout,
    caret: AmountCaret,
    calculator: AmountCalculatorState,
) {
    AmountEntryPad(
        amountText = state.amountText,
        scale = state.currency.scale,
        currencySymbol = state.currency.symbol,
        caret = caret,
        calculator = calculator,
        onAmountChange = onAmountChange,
        showQuickAmounts = layout.showQuickAmounts,
        keyHeight = layout.keyHeight,
    )
}

/** The currency-change, opening-balance-order and delete dialogs of an Expense / Income. */
@Composable
internal fun ExpenseIncomeDialogs(state: TransactionEditUiState, viewModel: TransactionEditViewModel) {
    state.reassignmentInfo?.let { info ->
        FinoraAlert(
            title = stringResource(if (info.sameNumber) R.string.currency_change_dialog_title else R.string.currency_change_dialog_title_other),
            text = reassignmentText(info),
            onConfirm = viewModel::onConfirmCurrencyChange,
            onDismiss = viewModel::onDismissReassignment,
            confirmLabel = stringResource(R.string.currency_change_dialog_confirm),
        )
    }

    if (state.showOpeningOrderDialog) {
        FinoraAlert(
            title = stringResource(R.string.account_form_initial_date),
            text = stringResource(R.string.transaction_form_opening_order_body),
            onConfirm = viewModel::onConfirmOpeningOrder,
            onDismiss = viewModel::onDismissOpeningOrder,
            confirmLabel = stringResource(R.string.action_confirm),
        )
    }

    if (state.showDeleteConfirm) {
        FinoraAlert(
            title = stringResource(R.string.transaction_form_delete_title),
            text = deleteText(state.deleteBalanceChanges),
            onConfirm = viewModel::onConfirmDelete,
            onDismiss = viewModel::onDismissDelete,
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
        )
    }
}

/** The one balance an ordinary transaction changes, or a line per account for a shared expense or one that several paid. */
@Composable
internal fun deleteText(changes: List<BalanceChange>): String =
    if (changes.size < 2) {
        stringResource(R.string.transaction_form_delete_body, changes.firstOrNull()?.money?.format().orEmpty())
    } else {
        // What a debt loses is a share; accounts only get their money back.
        val shared = changes.any { it.money.amountMinor < 0 }
        val body = stringResource(if (shared) R.string.transaction_form_delete_split_body else R.string.payment_delete_body)
        body + "\n" + balanceLines(changes)
    }

/** The amount in both currencies, what happens to the number, and a line for every balance that changes. */
@Composable
internal fun reassignmentText(info: ReassignmentDialogInfo): String {
    fun withCode(money: Money) = "${money.toPlainString()} ${money.currency.code}"
    val body = stringResource(
        if (info.sameNumber) R.string.currency_change_dialog_body else R.string.currency_change_dialog_body_other,
        withCode(info.before),
        withCode(info.after),
    )
    return if (info.balanceChanges.isEmpty()) body else body + "\n\n" + stringResource(R.string.balances_will_change) + "\n" + balanceLines(info.balanceChanges)
}

/** A line per account: "Main card: −50.00 zł". */
@Composable
private fun balanceLines(changes: List<BalanceChange>): String =
    changes.map { stringResource(R.string.balance_change, it.account.name, signedMoney(it.money)) }.joinToString("\n")

// ---------------------------------------------------------------------------
// Previews
// ---------------------------------------------------------------------------

@Preview(name = "New expense · light", showBackground = true, widthDp = 380, heightDp = 800)
@Composable
internal fun NewExpenseLightPreview() = ExpenseIncomePreviewContent(dark = false, stage = EditorStage.AMOUNT)

@Preview(name = "New expense · dark", showBackground = true, widthDp = 380, heightDp = 800)
@Composable
private fun NewExpenseDarkPreview() = ExpenseIncomePreviewContent(dark = true, stage = EditorStage.AMOUNT)

@Preview(name = "Shelf open · light", showBackground = true, widthDp = 380, heightDp = 800)
@Composable
internal fun ShelfOpenLightPreview() = ExpenseIncomePreviewContent(dark = false, stage = EditorStage.DETAILS)

@Preview(name = "Shelf open · dark", showBackground = true, widthDp = 380, heightDp = 800)
@Composable
private fun ShelfOpenDarkPreview() = ExpenseIncomePreviewContent(dark = true, stage = EditorStage.DETAILS)

@Preview(name = "New expense, 360×640 · light", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun NewExpenseSmallLightPreview() = ExpenseIncomePreviewContent(dark = false, stage = EditorStage.AMOUNT)

@Preview(name = "New expense, 360×640 · dark", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun NewExpenseSmallDarkPreview() = ExpenseIncomePreviewContent(dark = true, stage = EditorStage.AMOUNT)

@Preview(name = "Shelf open, 360×640 · light", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun ShelfOpenSmallLightPreview() = ExpenseIncomePreviewContent(dark = false, stage = EditorStage.DETAILS)

@Preview(name = "Shelf open, 360×640 · dark", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun ShelfOpenSmallDarkPreview() = ExpenseIncomePreviewContent(dark = true, stage = EditorStage.DETAILS)

@Composable
private fun ExpenseIncomePreviewContent(dark: Boolean, stage: EditorStage) {
    val usd = Currency("USD", 2, "$", "US Dollar")
    val account = Account(1, "Monobank", usd, AccountType.CASH, null, null, null, AccountStatus.ACTIVE, 0L)
    val state = TransactionEditUiState(
        amountText = "64.20",
        selectedAccountId = 1,
        accounts = listOf(PickableAccount(account, false)),
        balances = mapOf(1L to Money(112_000, usd)),
    )
    PreviewTheme(dark) {
        ExpenseIncomeEditor(
            state = state,
            actions = ExpenseIncomeActions(),
            calculator = AmountCalculatorState.initial(),
            stage = stage,
            onStageChange = {},
            topBar = { EditorTopBar(EditorMode.EXPENSE, isEdit = false, onClose = {}, onModeChange = {}, onDuplicate = null, onDelete = {}) },
            addAnother = false,
            onAddAnotherChange = {},
            onSave = {},
            shelfScroll = rememberScrollState(),
        )
    }
}
