package com.yehor.finora.ui.operations

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.input.SmallPill
import com.yehor.finora.designsystem.component.layout.trimTarget
import com.yehor.finora.designsystem.component.list.ShelfContentInset
import com.yehor.finora.designsystem.component.list.ShelfIcon
import com.yehor.finora.designsystem.component.list.ShelfRow
import com.yehor.finora.designsystem.component.list.ShelfValue
import com.yehor.finora.designsystem.component.receipt.DetailsAmount
import com.yehor.finora.designsystem.component.receipt.DetailsDivider
import com.yehor.finora.designsystem.component.receipt.DetailsField
import com.yehor.finora.designsystem.component.receipt.DetailsForm
import com.yehor.finora.designsystem.component.receipt.DetailsKind
import com.yehor.finora.designsystem.component.receipt.RoutePair
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.money.amountSymbols
import com.yehor.finora.domain.operation.TransferAmountParser
import com.yehor.finora.domain.operation.TransferDraftError

/**
 * The details of a Transfer as a [DetailsForm]: From, To, "They receive", category, date, note, tags and recent categories.
 * [target] and [onTargetChange] select which amount the keypad edits; [onStageChange] returns to the keypad.
 */
@Composable
internal fun ColumnScope.TransferDetailsBody(
    state: TransferEditUiState,
    target: TransferTarget,
    onTargetChange: (TransferTarget) -> Unit,
    onStageChange: (EditorStage) -> Unit,
    actions: TransferFormActions,
    pickers: TransferPickerState,
    onNavigateCreateCategory: ((String) -> Unit)?,
) {
    // Here and not above: the tags are folded again when the details open the next time.
    var choosingTags by rememberSaveable { mutableStateOf(false) }
    val tree = remember(state.categories) { CategoryTree(state.categories) }
    val symbols = remember { amountSymbols() }

    val source = state.sourceAccount
    val dest = state.destAccount
    val sentCurrency = state.sentCurrency()
    val receivedCurrency = state.receivedCurrency()
    val editingSent = target == TransferTarget.SENT

    val sameAccounts = TransferDraftError.SAME_ACCOUNTS in state.errors
    val receivedError = transferAmountError(state, sent = false, editingSent = editingSent)

    val sameCurrency = source != null && dest != null && source.currency.code == dest.currency.code
    val currenciesKnownEqual = source == null || dest == null || sameCurrency
    // "They receive" is its own row across currencies, and also while a same-currency amount was unlinked by hand;
    // a linked same-currency transfer offers "Different amount" (e.g. a fee) on the To row instead.
    val showReceiveRow = TransferFormLogic.showReceivedRow(source?.currency, dest?.currency, state.receivedLinked)
    val showDifferentAmount = TransferFormLogic.showDifferentAmountAction(source?.currency, dest?.currency, state.receivedLinked)

    val sentMinor = (TransferAmountParser.parse(state.sentText, sentCurrency) as? TransferAmountParser.Result.Value)?.minor
    val receivedMinor = (TransferAmountParser.parse(state.receivedText, receivedCurrency) as? TransferAmountParser.Result.Value)?.minor
    val sourceBalance = source?.let { state.balances[it.id] }
    val destBalance = dest?.let { state.balances[it.id] }
    val sourceAfter = if (!state.isEdit && sourceBalance != null && sentMinor != null) {
        runCatching { Money(Math.subtractExact(sourceBalance.amountMinor, sentMinor), sourceBalance.currency) }.getOrNull()
    } else {
        null
    }
    val destAfter = if (!state.isEdit && destBalance != null && receivedMinor != null) {
        runCatching { Money(Math.addExact(destBalance.amountMinor, receivedMinor), destBalance.currency) }.getOrNull()
    } else {
        null
    }

    val receivedHint: String? = when {
        receivedError != null -> null
        !currenciesKnownEqual && state.receivedText.isEmpty() ->
            stringResource(R.string.transfer_form_enter_received, receivedCurrency.code)
        else -> null
    }
    // The rate is only meaningful across currencies and follows both typed amounts live.
    val rateText = state.effectiveRate?.takeIf { !currenciesKnownEqual }?.let {
        trimRate(it.forward, symbols) + " · " + trimRate(it.inverse, symbols)
    }
    val showRelink = !state.receivedLinked && currenciesKnownEqual && state.sentText.isNotEmpty()
    val theyReceive = stringResource(R.string.editor_they_receive)

    val sameAccountsText = stringResource(R.string.transfer_form_error_same_accounts)
    val amount = DetailsAmount(
        // The two accounts below say which way it goes.
        sign = "",
        number = AmountKeypad.format(state.sentText, symbols.groupingSeparator, symbols.decimalSeparator),
        symbol = sentCurrency.symbol,
        isError = transferAmountError(state, sent = true, editingSent = editingSent) != null,
        editLabel = stringResource(R.string.editor_edit_amount),
        onEdit = {
            onTargetChange(TransferTarget.SENT)
            onStageChange(EditorStage.AMOUNT)
        },
    )
    val fields = listOf(
        DetailsField(DetailsKind.ROUTE) {
            RoutePair(
                from = {
                    AccountShelfRow(
                        label = stringResource(R.string.transfer_form_from),
                        account = source,
                        balance = sourceBalance,
                        symbols = symbols,
                        balanceAfter = sourceAfter,
                        error = sameAccountsText.takeIf { sameAccounts },
                        onClick = { pickers.side = AccountSide.SOURCE },
                    )
                },
                swap = { RoundIconButton(AppIcons.SwapVertical, stringResource(R.string.transfer_form_swap), actions.onSwap) },
                to = { swap ->
                    AccountShelfRow(
                        label = stringResource(R.string.transfer_form_to),
                        account = dest,
                        balance = destBalance,
                        symbols = symbols,
                        balanceAfter = destAfter,
                        onClick = { pickers.side = AccountSide.DEST },
                        extraTrailing = swap,
                        below = if (showDifferentAmount) {
                            {
                                // Typing the received amount on the keypad unlinks it from the sent one.
                                SmallPill(
                                    label = stringResource(R.string.editor_different_amount),
                                    onClick = {
                                        onTargetChange(TransferTarget.RECEIVED)
                                        onStageChange(EditorStage.AMOUNT)
                                    },
                                    modifier = Modifier.padding(start = ShelfContentInset, top = FinoraSpacing.sm).trimTarget(),
                                )
                            }
                        } else {
                            null
                        },
                    )
                },
            )
            if (showReceiveRow) {
                DetailsDivider()
                ShelfRow(
                    icon = { ShelfIcon(AppIcons.Currency) },
                    label = theyReceive,
                    onClick = {
                        onTargetChange(TransferTarget.RECEIVED)
                        onStageChange(EditorStage.AMOUNT)
                    },
                    supporting = receivedError ?: receivedHint ?: rateText,
                    supportingIsError = receivedError != null,
                    trailing = {
                        if (showRelink) {
                            SmallPill(
                                label = stringResource(R.string.txn_transfer_same_amount),
                                onClick = {
                                    actions.onRelinkReceived()
                                    onTargetChange(TransferTarget.SENT)
                                },
                            )
                        }
                        ShelfValue(
                            "+" + transferAmountDisplay(state.receivedText, receivedCurrency, symbols),
                            muted = state.receivedText.isEmpty(),
                            color = if (receivedError != null) MaterialTheme.colorScheme.error else null,
                        )
                    },
                )
            }
        },
        DetailsField(DetailsKind.CATEGORY) {
            CategoryShelfRow(
                tree = tree,
                categoryType = CategoryType.TRANSFER,
                selectedCategoryId = state.selectedCategoryId,
                showUncategorized = state.isEdit && !state.hadCategoryBefore,
                showError = TransferDraftError.CATEGORY_MISSING in state.errors && state.sentText.isNotBlank(),
                onClick = { pickers.category = true },
            )
        },
        DetailsField(DetailsKind.DATE) {
            DateShelfRow(
                date = state.date,
                time = state.time,
                isFuture = TransferDraftError.DATE_IN_FUTURE in state.errors,
                onOpenPicker = { pickers.dateTime = true },
                onDateChange = actions.onDateChange,
                onTimeChange = actions.onTimeChange,
            )
        },
        DetailsField(DetailsKind.NOTE) {
            NoteShelfRow(
                label = stringResource(R.string.transaction_form_description),
                hint = stringResource(R.string.txn_transfer_note_hint),
                description = state.description,
                isTooLong = TransferDraftError.DESCRIPTION_TOO_LONG in state.errors,
                onChange = actions.onDescriptionChange,
                head = entryHead(state.selectedCategoryId?.let(tree::category), CategoryType.TRANSFER, state.date, state.time),
            )
        },
        tagsField(state.selectedTagIds.isNotEmpty() || state.pendingTagNames.isNotEmpty(), choosingTags, { choosingTags = it }) {
            TagsShelfRow(
                allTags = state.allTags,
                selectedTagIds = state.selectedTagIds,
                pendingTagNames = state.pendingTagNames,
                onToggleTag = actions.onToggleTag,
                onAddPendingTag = actions.onAddPendingTag,
                onRemovePendingTag = actions.onRemovePendingTag,
                editing = choosingTags,
                onEditingChange = { choosingTags = it },
            )
        },
        DetailsField(DetailsKind.SHORTCUTS) {
            RecentCategoriesRow(
                tree = tree,
                categoryType = CategoryType.TRANSFER,
                selectedCategoryId = state.selectedCategoryId,
                recentCategoryIds = state.recentCategoryIds,
                onSelectRecent = actions.onCategoryChange,
                onCreateCategory = onNavigateCreateCategory?.let { create -> { create(CategoryType.TRANSFER.name) } },
            )
        },
    )
    DetailsForm(amount, fields)
}

/** The save CTA of a Transfer; it says what is missing while disabled. */
@Composable
internal fun ColumnScope.TransferDetailsFooter(state: TransferEditUiState, onSave: () -> Unit) {
    PrimaryButton(transferCtaLabel(TransferFormLogic.blocker(state.errors)), onClick = onSave, enabled = state.canSave)
}
