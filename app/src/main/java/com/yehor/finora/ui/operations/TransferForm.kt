package com.yehor.finora.ui.operations

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.dialog.FinoraAlert
import com.yehor.finora.designsystem.component.input.SmallPill
import com.yehor.finora.designsystem.component.receipt.DetailsState
import com.yehor.finora.designsystem.component.receipt.rememberDetailsState
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.money.amountSymbols
import com.yehor.finora.domain.operation.TransferDraftError
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.LocalTime

// The Transfer mode of the unified editor: keypad screen, details shelf (From, To, They receive, ...), CTA and dialogs.

/** Which of the two transfer amounts the amount block and keypad currently edit. */
internal enum class TransferTarget { SENT, RECEIVED }

internal class TransferFormActions(
    val onSentChange: (String) -> Unit = {},
    val onReceivedChange: (String) -> Unit = {},
    val onRelinkReceived: () -> Unit = {},
    val onSourceChange: (Long) -> Unit = {},
    val onDestChange: (Long) -> Unit = {},
    val onNewDebt: (side: AccountSide, name: String, currency: Currency) -> Unit = { _, _, _ -> },
    val onSwap: () -> Unit = {},
    val onCategoryChange: (Long?) -> Unit = {},
    val onDateChange: (LocalDate) -> Unit = {},
    val onTimeChange: (LocalTime) -> Unit = {},
    val onDescriptionChange: (String) -> Unit = {},
    val onToggleTag: (Long) -> Unit = {},
    val onAddPendingTag: (String) -> Unit = {},
    val onRemovePendingTag: (String) -> Unit = {},
)

internal fun TransferEditViewModel.formActions() = TransferFormActions(
    onSentChange = ::onSentChange,
    onReceivedChange = ::onReceivedChange,
    onRelinkReceived = ::onRelinkReceived,
    onSourceChange = ::onSourceChange,
    onDestChange = ::onDestChange,
    onNewDebt = ::onNewDebt,
    onSwap = ::onSwap,
    onCategoryChange = ::onCategoryChange,
    onDateChange = ::onDateChange,
    onTimeChange = ::onTimeChange,
    onDescriptionChange = ::onDescriptionChange,
    onToggleTag = ::onToggleTag,
    onAddPendingTag = ::onAddPendingTag,
    onRemovePendingTag = ::onRemovePendingTag,
)

private val SENT_ERRORS = setOf(
    TransferDraftError.SENT_AMOUNT_INVALID,
    TransferDraftError.SENT_AMOUNT_TOO_PRECISE,
    TransferDraftError.SENT_AMOUNT_NOT_POSITIVE,
    TransferDraftError.SENT_AMOUNT_OUT_OF_RANGE,
)

private val RECEIVED_ERRORS = setOf(
    TransferDraftError.RECEIVED_AMOUNT_INVALID,
    TransferDraftError.RECEIVED_AMOUNT_TOO_PRECISE,
    TransferDraftError.RECEIVED_AMOUNT_NOT_POSITIVE,
    TransferDraftError.RECEIVED_AMOUNT_OUT_OF_RANGE,
)

private fun fallbackCurrency(state: TransferEditUiState): Currency =
    formCurrency(state.sourceAccount?.currency ?: state.destAccount?.currency, state.displayCurrency)

internal fun TransferEditUiState.sentCurrency(): Currency = sourceAccount?.currency ?: fallbackCurrency(this)

internal fun TransferEditUiState.receivedCurrency(): Currency = destAccount?.currency ?: fallbackCurrency(this)

/** The currency a new person on [side] starts with: the other side's, or what this side shows while there is no other. */
internal fun TransferEditUiState.newDebtCurrency(side: AccountSide): Currency =
    if (side == AccountSide.SOURCE) destAccount?.currency ?: sentCurrency() else sourceAccount?.currency ?: receivedCurrency()

/** The amount text the keypad edits for [target]. */
internal fun TransferEditUiState.textFor(target: TransferTarget): String =
    if (target == TransferTarget.SENT) sentText else receivedText

internal fun transferAmountDisplay(text: String, currency: Currency, symbols: DecimalFormatSymbols): String =
    editorAmountDisplay(text, currency.symbol, symbols)

/** The amount error of one side, or null; the overflow flag belongs to the side being edited. */
@Composable
internal fun transferAmountError(state: TransferEditUiState, sent: Boolean, editingSent: Boolean): String? {
    val e = state.errors
    val overflow = state.isOverflow && editingSent == sent
    val failed = e.any { it in (if (sent) SENT_ERRORS else RECEIVED_ERRORS) } || overflow
    if (!failed) return null
    val range = if (sent) TransferDraftError.SENT_AMOUNT_OUT_OF_RANGE in e else TransferDraftError.RECEIVED_AMOUNT_OUT_OF_RANGE in e
    val invalid = if (sent) TransferDraftError.SENT_AMOUNT_INVALID in e else TransferDraftError.RECEIVED_AMOUNT_INVALID in e
    val precise = if (sent) TransferDraftError.SENT_AMOUNT_TOO_PRECISE in e else TransferDraftError.RECEIVED_AMOUNT_TOO_PRECISE in e
    return stringResource(
        when {
            overflow || range -> R.string.transaction_form_error_amount_range
            invalid -> R.string.transaction_form_error_amount_invalid
            precise -> R.string.transaction_form_error_amount_precise
            else -> R.string.transaction_form_error_amount_positive
        },
    )
}

/**
 * Keypad screen + details shelf for Transfer. The keypad edits the sent amount, or the received one while
 * [target] is [TransferTarget.RECEIVED] (chosen from the "They receive" row or the pill under the amount).
 * [calculator] must be the one for [target] (see [calculatorKey]).
 */
@Composable
internal fun TransferEditor(
    state: TransferEditUiState,
    target: TransferTarget,
    onTargetChange: (TransferTarget) -> Unit,
    actions: TransferFormActions,
    calculator: AmountCalculatorState,
    stage: EditorStage,
    onStageChange: (EditorStage) -> Unit,
    topBar: @Composable () -> Unit,
    onSave: () -> Unit,
    shelfScroll: ScrollState,
    onNavigateCreateCategory: ((String) -> Unit)? = null,
    overlay: @Composable () -> Unit = {},
    kindSwipe: KindSwipe? = null,
    details: DetailsState = rememberDetailsState(),
) {
    val pickers = rememberTransferPickerState()
    // One caret per side: switching sides starts at the end of the other amount.
    val caret = rememberAmountCaret(state.textFor(target), target)

    EditorScaffold(
        stage = stage,
        onStageChange = onStageChange,
        topBar = topBar,
        amount = { layout ->
            TransferAmount(state, target, onTargetChange, layout, caret, calculator, actions, onAccountClick = { pickers.side = it })
        },
        keypad = { layout -> TransferKeypad(state, target, actions, layout, caret, calculator) },
        ctaEnabled = !calculator.hasError,
        onBeforeNext = { calculator.close() },
        shelfScroll = shelfScroll,
        shelfContent = {
            TransferDetailsBody(
                state = state,
                target = target,
                onTargetChange = onTargetChange,
                onStageChange = onStageChange,
                actions = actions,
                pickers = pickers,
                onNavigateCreateCategory = onNavigateCreateCategory,
            )
        },
        shelfFooter = { TransferDetailsFooter(state, onSave) },
        overlay = overlay,
        kindSwipe = kindSwipe,
        details = details,
    )

    TransferPickers(state, actions, pickers, onNavigateCreateCategory)
}

/**
 * The keypad screen's amount block of a Transfer: the amount [target] edits, its error, that side's account pill
 * ([onAccountClick] gets the side) and the pill that switches between the two amounts.
 */
@Composable
internal fun TransferAmount(
    state: TransferEditUiState,
    target: TransferTarget,
    onTargetChange: (TransferTarget) -> Unit,
    layout: EditorLayout,
    caret: AmountCaret,
    calculator: AmountCalculatorState,
    actions: TransferFormActions,
    onAccountClick: (AccountSide) -> Unit,
) {
    val symbols = remember { amountSymbols() }
    val source = state.sourceAccount
    val dest = state.destAccount
    val sentCurrency = state.sentCurrency()
    val receivedCurrency = state.receivedCurrency()
    val editingSent = target == TransferTarget.SENT
    val activeCurrency = if (editingSent) sentCurrency else receivedCurrency
    val activeText = if (editingSent) state.sentText else state.receivedText
    val activeError = calculatorErrorText(calculator) ?: transferAmountError(state, sent = editingSent, editingSent = editingSent)
    val onActiveChange = if (editingSent) actions.onSentChange else actions.onReceivedChange
    val showReceiveRow = TransferFormLogic.showReceivedRow(source?.currency, dest?.currency, state.receivedLinked)
    val theyReceive = stringResource(R.string.editor_they_receive)

    AmountBlock(
        sign = if (editingSent) FORM_MINUS else "+",
        amountText = activeText,
        currencySymbol = activeCurrency.symbol,
        symbols = symbols,
        error = activeError,
        maxFontSize = layout.amountMaxFontSize,
        caret = caret,
        calculator = calculator,
        caption = if (editingSent) null else theyReceive,
        spacing = layout.amountSpacing,
    ) {
        AccountPillRow(!layout.showQuickAmounts, calculator, activeText, onActiveChange) { modifier ->
            AccountSelectorPill(
                account = if (editingSent) source else dest,
                balance = (if (editingSent) source else dest)?.let { state.balances[it.id] },
                symbols = symbols,
                onClick = { onAccountClick(if (editingSent) AccountSide.SOURCE else AccountSide.DEST) },
                modifier = modifier,
            )
        }
    }
    // Switches the keypad between the two amounts (also the way back after choosing "Different amount").
    if (showReceiveRow || !editingSent) {
        SmallPill(
            label = if (editingSent) {
                "$theyReceive  +" + transferAmountDisplay(state.receivedText, receivedCurrency, symbols)
            } else {
                stringResource(R.string.transfer_form_from) + "  " + FORM_MINUS +
                    transferAmountDisplay(state.sentText, sentCurrency, symbols)
            },
            onClick = {
                calculator.close()?.let(onActiveChange)
                onTargetChange(if (editingSent) TransferTarget.RECEIVED else TransferTarget.SENT)
            },
        )
    }
}

/** Quick amounts (when they fit) and the number pad for the amount [target] edits. */
@Composable
internal fun TransferKeypad(
    state: TransferEditUiState,
    target: TransferTarget,
    actions: TransferFormActions,
    layout: EditorLayout,
    caret: AmountCaret,
    calculator: AmountCalculatorState,
) {
    val editingSent = target == TransferTarget.SENT
    val activeCurrency = if (editingSent) state.sentCurrency() else state.receivedCurrency()
    AmountEntryPad(
        amountText = if (editingSent) state.sentText else state.receivedText,
        scale = activeCurrency.scale,
        currencySymbol = activeCurrency.symbol,
        caret = caret,
        calculator = calculator,
        onAmountChange = if (editingSent) actions.onSentChange else actions.onReceivedChange,
        showQuickAmounts = layout.showQuickAmounts,
        keyHeight = layout.keyHeight,
    )
}

/** "1 USD = 41.2500 UAH" shown as "1 USD = 41.25 UAH": trailing zeros trimmed, at least two decimals kept. */
internal fun trimRate(rate: String, symbols: DecimalFormatSymbols): String =
    Regex("""(\d+)\.(\d+)""").replace(rate) { m ->
        val fraction = m.groupValues[2].trimEnd('0').padEnd(2, '0')
        m.groupValues[1] + symbols.decimalSeparator + fraction
    }

/** The CTA says what is missing while it is disabled, otherwise "Save transfer". */
@Composable
internal fun transferCtaLabel(blocker: TransferBlocker?): String = stringResource(
    when (blocker) {
        TransferBlocker.SENT_EMPTY -> R.string.transaction_form_error_amount_empty
        TransferBlocker.SOURCE_MISSING -> R.string.txn_error_from_missing
        TransferBlocker.DEST_MISSING -> R.string.txn_error_to_missing
        TransferBlocker.SAME_ACCOUNTS -> R.string.transfer_form_error_same_accounts
        TransferBlocker.RECEIVED_EMPTY -> R.string.txn_error_received_empty
        TransferBlocker.CATEGORY_MISSING -> R.string.transaction_form_error_category_missing
        null -> R.string.editor_save_transfer
    },
)

// ---------------------------------------------------------------------------
// Dialogs
// ---------------------------------------------------------------------------

@Composable
internal fun TransferDialogs(state: TransferEditUiState, viewModel: TransferEditViewModel) {
    state.currencyChangeLines?.let { lines ->
        FinoraAlert(
            title = stringResource(R.string.currency_change_dialog_title),
            text = stringResource(R.string.transfer_currency_change_body, lines.joinToString("\n")),
            onConfirm = { viewModel.save(confirmCurrencyChange = true) },
            onDismiss = viewModel::onDismissCurrencyChange,
            confirmLabel = stringResource(R.string.currency_change_dialog_confirm),
        )
    }

    if (state.showOpeningOrderDialog) {
        FinoraAlert(
            title = stringResource(R.string.account_form_initial_date),
            text = stringResource(R.string.transfer_form_opening_order_body),
            onConfirm = {
                viewModel.onDismissOpeningOrder()
                // The currency check runs before the opening-order check, so a currency
                // change has already been confirmed when this dialog appears.
                viewModel.save(confirmCurrencyChange = true, moveOpeningBalanceBack = true)
            },
            onDismiss = viewModel::onDismissOpeningOrder,
            confirmLabel = stringResource(R.string.action_confirm),
        )
    }

    if (state.showDeleteConfirm) {
        FinoraAlert(
            title = stringResource(R.string.transfer_form_delete_title),
            text = stringResource(
                R.string.transfer_form_delete_body,
                state.deleteSentBack?.format().orEmpty(),
                state.deleteReceivedRemoved?.format().orEmpty(),
            ),
            onConfirm = viewModel::onConfirmDelete,
            onDismiss = viewModel::onDismissDelete,
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
        )
    }
}

// ---------------------------------------------------------------------------
// Previews
// ---------------------------------------------------------------------------

@Preview(name = "Transfer, two currencies · light", showBackground = true, widthDp = 380, heightDp = 800)
@Composable
internal fun TransferCrossCurrencyLightPreview() = TransferPreviewContent(dark = false, stage = EditorStage.DETAILS)

@Preview(name = "Transfer, two currencies · dark", showBackground = true, widthDp = 380, heightDp = 800)
@Composable
private fun TransferCrossCurrencyDarkPreview() = TransferPreviewContent(dark = true, stage = EditorStage.DETAILS)

@Preview(name = "Transfer keypad · light", showBackground = true, widthDp = 380, heightDp = 800)
@Composable
internal fun TransferKeypadLightPreview() = TransferPreviewContent(dark = false, stage = EditorStage.AMOUNT)

@Preview(name = "Transfer keypad · dark", showBackground = true, widthDp = 380, heightDp = 800)
@Composable
private fun TransferKeypadDarkPreview() = TransferPreviewContent(dark = true, stage = EditorStage.AMOUNT)

@Preview(name = "Transfer keypad, 360×640 · light", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun TransferKeypadSmallLightPreview() = TransferPreviewContent(dark = false, stage = EditorStage.AMOUNT)

@Preview(name = "Transfer keypad, 360×640 · dark", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun TransferKeypadSmallDarkPreview() = TransferPreviewContent(dark = true, stage = EditorStage.AMOUNT)

@Composable
private fun TransferPreviewContent(dark: Boolean, stage: EditorStage) {
    val pln = Currency("PLN", 2, "zł", "Zloty")
    val usd = Currency("USD", 2, "$", "US Dollar")
    fun account(id: Long, name: String, currency: Currency) =
        Account(id, name, currency, AccountType.CASH, null, null, null, AccountStatus.ACTIVE, 0L)
    val cash = account(1, "Cash", pln)
    val savings = account(2, "Savings", usd)
    val state = TransferEditUiState(
        sourceAccountId = 1,
        destAccountId = 2,
        sentText = "100",
        receivedText = "25",
        receivedLinked = false,
        allAccounts = listOf(cash, savings),
        sourceChoices = listOf(PickableAccount(cash, false)),
        destChoices = listOf(PickableAccount(savings, false)),
        balances = mapOf(1L to Money(250_000, pln), 2L to Money(80_000, usd)),
        effectiveRate = TransferFormLogic.effectiveRate("100", "25", pln, usd),
    )
    PreviewTheme(dark) {
        TransferEditor(
            state = state,
            target = TransferTarget.SENT,
            onTargetChange = {},
            actions = TransferFormActions(),
            calculator = AmountCalculatorState.initial(),
            stage = stage,
            onStageChange = {},
            topBar = { EditorTopBar(EditorMode.TRANSFER, isEdit = false, onClose = {}, onModeChange = {}, onDuplicate = null, onDelete = {}) },
            onSave = {},
            shelfScroll = rememberScrollState(),
        )
    }
}
