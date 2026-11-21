package com.yehor.finora.ui.operations

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.FinoraSnackbarHost
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionDraftError
import com.yehor.finora.domain.operation.TransactionKind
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
        onSaved = dismiss::dismiss,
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
 * Used by [TransactionCreateScreen].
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
    val topBar: @Composable () -> Unit = {
        EditorTopBar(
            mode = mode,
            isEdit = isEdit,
            onClose = onBack,
            onModeChange = controller::changeMode,
            onDuplicate = onDuplicate?.let { duplicate ->
                { controller.operationId?.let { duplicate(it, controller.mode) } }
            },
            onDelete = controller::requestDelete,
        )
    }
    val overlay: @Composable () -> Unit = { FinoraSnackbarHost(controller.snackbarHostState) }

    if (controller.isTransfer) {
        val transferState = controller.transferState
        TransferEditor(
            state = transferState,
            target = controller.transferTarget,
            onTargetChange = { controller.transferTarget = it },
            actions = transferViewModel.formActions(),
            stage = controller.stage,
            onStageChange = { controller.stage = it },
            topBar = topBar,
            onSave = controller::save,
            shelfScroll = controller.shelfScroll,
            onNavigateCreateCategory = onNavigateCreateCategory,
            overlay = overlay,
        )
        TransferDialogs(transferState, transferViewModel)
    } else {
        val state = controller.state
        ExpenseIncomeEditor(
            state = state,
            actions = viewModel.formActions(),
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
    val onCategoryChange: (Long?) -> Unit = {},
    val onDateChange: (LocalDate) -> Unit = {},
    val onTimeChange: (LocalTime) -> Unit = {},
    val onDescriptionChange: (String) -> Unit = {},
    val onToggleTag: (Long) -> Unit = {},
    val onAddPendingTag: (String) -> Unit = {},
    val onRemovePendingTag: (String) -> Unit = {},
)

internal fun TransactionEditViewModel.formActions() = ExpenseIncomeActions(
    onAmountChange = ::onAmountChange,
    onAccountChange = ::onAccountChange,
    onCategoryChange = ::onCategoryChange,
    onDateChange = ::onDateChange,
    onTimeChange = ::onTimeChange,
    onDescriptionChange = ::onDescriptionChange,
    onToggleTag = ::onToggleTag,
    onAddPendingTag = ::onAddPendingTag,
    onRemovePendingTag = ::onRemovePendingTag,
)

/** Keypad screen + details shelf for Expense and Income, with the pickers that belong to them. */
@Composable
internal fun ExpenseIncomeEditor(
    state: TransactionEditUiState,
    actions: ExpenseIncomeActions,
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
) {
    val pickers = rememberExpenseIncomePickerState()
    val caret = rememberAmountCaret(state.amountText)
    val ctaLabel = expenseIncomeCtaLabel(state)

    EditorScaffold(
        stage = stage,
        onStageChange = onStageChange,
        topBar = topBar,
        amount = { layout -> ExpenseIncomeAmount(state, layout, caret, onAccountClick = { pickers.account = true }) },
        keypad = { layout -> ExpenseIncomeKeypad(state, actions.onAmountChange, layout, caret) },
        shelfKindLabel = expenseIncomeKindLabel(state),
        shelfScroll = shelfScroll,
        shelfContent = {
            ExpenseIncomeDetailsBody(state, actions, pickers, onNavigateCreateCategory, onOpenSchedule)
        },
        shelfFooter = {
            ExpenseIncomeDetailsFooter(state, ctaLabel, onSave, addAnother, onAddAnotherChange)
        },
        overlay = overlay,
    )

    ExpenseIncomePickers(state, actions, pickers, onNavigateCreateCategory)
}

/** "Expense" or "Income", the kind shown next to "Details". */
@Composable
internal fun expenseIncomeKindLabel(state: TransactionEditUiState): String =
    stringResource(if (state.kind == TransactionKind.INCOME) R.string.transaction_kind_income else R.string.transaction_kind_expense)

/** The amount's validation message, or null. */
@Composable
internal fun expenseIncomeAmountError(state: TransactionEditUiState): String? = when {
    state.isOverflow || TransactionDraftError.AMOUNT_OUT_OF_RANGE in state.errors ->
        stringResource(R.string.transaction_form_error_amount_range)
    TransactionDraftError.AMOUNT_INVALID in state.errors ->
        stringResource(R.string.transaction_form_error_amount_invalid)
    TransactionDraftError.AMOUNT_TOO_PRECISE in state.errors ->
        stringResource(R.string.transaction_form_error_amount_precise)
    TransactionDraftError.AMOUNT_NOT_POSITIVE in state.errors ->
        stringResource(R.string.transaction_form_error_amount_positive)
    else -> null
}

/** The keypad screen's amount block of an Expense / Income: the big amount, its error and the account pill. */
@Composable
internal fun ExpenseIncomeAmount(
    state: TransactionEditUiState,
    layout: EditorLayout,
    caret: AmountCaret,
    onAccountClick: () -> Unit,
) {
    val symbols = remember { DecimalFormatSymbols.getInstance() }
    val selectedAccount = state.selectedAccount
    val amountError = expenseIncomeAmountError(state)
    EditorAmount(
        sign = if (state.kind == TransactionKind.INCOME) "+" else FORM_MINUS,
        amountText = state.amountText,
        currencySymbol = state.currency.symbol,
        symbols = symbols,
        isError = amountError != null,
        maxFontSize = layout.amountMaxFontSize,
        caret = caret,
    )
    if (amountError != null) {
        Text(amountError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
    AccountPill(selectedAccount, selectedAccount?.let { state.balances[it.id] }, symbols, onClick = onAccountClick)
}

/** Quick amounts (when they fit) and the number pad of an Expense / Income. */
@Composable
internal fun ExpenseIncomeKeypad(
    state: TransactionEditUiState,
    onAmountChange: (String) -> Unit,
    layout: EditorLayout,
    caret: AmountCaret,
) {
    val symbols = remember { DecimalFormatSymbols.getInstance() }
    val currency = state.currency
    if (layout.showQuickAmounts) QuickAmountRow(state.amountText, currency.symbol, onAmountChange)
    NumberPad(
        decimalLabel = symbols.decimalSeparator.toString(),
        decimalEnabled = currency.scale > 0,
        onKey = { onAmountChange(caret.applyKey(state.amountText, it, currency.scale)) },
        onClear = { onAmountChange("") },
        keyHeight = layout.keyHeight,
    )
}

/** The currency-change, opening-balance-order and delete dialogs of an Expense / Income. */
@Composable
internal fun ExpenseIncomeDialogs(state: TransactionEditUiState, viewModel: TransactionEditViewModel) {
    state.reassignmentInfo?.let { info ->
        AlertDialog(
            onDismissRequest = viewModel::onDismissReassignment,
            title = { Text(stringResource(R.string.currency_change_dialog_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.currency_change_dialog_body,
                        info.oldFormatted,
                        info.newFormatted,
                        info.oldAccountName,
                        if (info.isExpense) "+${info.oldFormatted}" else "−${info.oldFormatted}",
                        info.newAccountName,
                        if (info.isExpense) "−${info.newFormatted}" else "+${info.newFormatted}",
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::onConfirmCurrencyChange) {
                    Text(stringResource(R.string.currency_change_dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::onDismissReassignment) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (state.showOpeningOrderDialog) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissOpeningOrder,
            title = { Text(stringResource(R.string.account_form_initial_date)) },
            text = { Text(stringResource(R.string.transaction_form_opening_order_body)) },
            confirmButton = {
                TextButton(onClick = viewModel::onConfirmOpeningOrder) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::onDismissOpeningOrder) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (state.showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissDelete,
            title = { Text(stringResource(R.string.transaction_form_delete_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.transaction_form_delete_body,
                        state.deleteBalanceChange?.format().orEmpty(),
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::onConfirmDelete) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::onDismissDelete) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

// ---------------------------------------------------------------------------
// Previews
// ---------------------------------------------------------------------------

@Preview(name = "New expense · light", showBackground = true, widthDp = 380, heightDp = 800)
@Composable
private fun NewExpenseLightPreview() = ExpenseIncomePreviewContent(dark = false, stage = EditorStage.AMOUNT)

@Preview(name = "New expense · dark", showBackground = true, widthDp = 380, heightDp = 800)
@Composable
private fun NewExpenseDarkPreview() = ExpenseIncomePreviewContent(dark = true, stage = EditorStage.AMOUNT)

@Preview(name = "Shelf open · light", showBackground = true, widthDp = 380, heightDp = 800)
@Composable
private fun ShelfOpenLightPreview() = ExpenseIncomePreviewContent(dark = false, stage = EditorStage.DETAILS)

@Preview(name = "Shelf open · dark", showBackground = true, widthDp = 380, heightDp = 800)
@Composable
private fun ShelfOpenDarkPreview() = ExpenseIncomePreviewContent(dark = true, stage = EditorStage.DETAILS)

@Preview(name = "New expense, 360×640 · light", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun NewExpenseSmallLightPreview() = ExpenseIncomePreviewContent(dark = false, stage = EditorStage.AMOUNT)

@Preview(name = "New expense, 360×640 · dark", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun NewExpenseSmallDarkPreview() = ExpenseIncomePreviewContent(dark = true, stage = EditorStage.AMOUNT)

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
