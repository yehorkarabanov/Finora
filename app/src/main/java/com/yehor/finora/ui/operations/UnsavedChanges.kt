package com.yehor.finora.ui.operations

import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.account.keepOnly
import com.yehor.finora.domain.split.SplitDraft
import java.time.LocalDate
import java.time.LocalTime

/**
 * What a save of a transaction writes. The editor compares the current fields with the snapshot taken once the
 * form was ready; screen state (dialogs, errors, the kind tab of a new form, "save and add another") is left out.
 */
data class TransactionFields(
    val amountText: String,
    val accountId: Long?,
    val categoryId: Long?,
    val date: LocalDate,
    val time: LocalTime,
    val description: String,
    val tagIds: Set<Long>,
    val pendingTagNames: List<String>,
    val split: SplitDraft?,
    val payment: SplitDraft?,
    val eventId: Long?,
)

/** What a save of a transfer writes. */
data class TransferFields(
    val sentText: String,
    val receivedText: String,
    val sourceAccountId: Long?,
    val destAccountId: Long?,
    val categoryId: Long?,
    val date: LocalDate,
    val time: LocalTime,
    val description: String,
    val tagIds: Set<Long>,
    val pendingTagNames: List<String>,
)

internal fun TransactionEditUiState.savedFields() = TransactionFields(
    amountText = amountText,
    accountId = selectedAccountId,
    categoryId = selectedCategoryId,
    date = date,
    time = time,
    description = description,
    tagIds = selectedTagIds,
    pendingTagNames = pendingTagNames,
    split = split,
    payment = payment,
    eventId = eventId,
)

internal fun TransferEditUiState.savedFields() = TransferFields(
    sentText = sentText,
    receivedText = receivedText,
    sourceAccountId = sourceAccountId,
    destAccountId = destAccountId,
    categoryId = selectedCategoryId,
    date = date,
    time = time,
    description = description,
    tagIds = selectedTagIds,
    pendingTagNames = pendingTagNames,
)

internal fun TransactionEditUiState.withBaseline() = copy(baseline = savedFields())

internal fun TransferEditUiState.withBaseline() = copy(baseline = savedFields())

/**
 * Carries over what was typed on the Transfer tab. The amount and description only fill empty fields; the
 * account replaces the default one, and a date/time is passed only when the user deliberately picked it there.
 * With [rebase] the result becomes the new baseline (the tab it came from held nothing worth keeping). [newDebts] are
 * the other tab's people who don't exist yet; the one who becomes the account comes along.
 */
internal fun TransactionEditUiState.prefilled(
    amountText: String,
    accountId: Long?,
    date: LocalDate?,
    time: LocalTime?,
    description: String,
    rebase: Boolean,
    newDebts: List<NewDebt> = emptyList(),
): TransactionEditUiState {
    val account = accountId ?: selectedAccountId
    val next = copy(
        amountText = if (this.amountText.isEmpty()) amountText else this.amountText,
        selectedAccountId = account,
        // An account chosen on the other tab pays alone.
        payment = payment.takeIf { account == selectedAccountId },
        newDebts = newDebtsWith(account, among = this.newDebts.with(newDebts)),
        date = date ?: this.date,
        time = time ?: this.time,
        description = if (this.description.isEmpty()) description else this.description,
    )
    return if (rebase) next.withBaseline() else next
}

/**
 * Same for the Transfer tab: the account becomes From, and a To equal to it is cleared. It never rebases: the
 * caller re-syncs the received amount first and takes the baseline after that ([TransferEditViewModel.prefill]).
 */
internal fun TransferEditUiState.prefilled(
    amountText: String,
    accountId: Long?,
    date: LocalDate?,
    time: LocalTime?,
    description: String,
    newDebts: List<NewDebt> = emptyList(),
): TransferEditUiState {
    val source = accountId ?: sourceAccountId
    val dest = if (accountId != null && accountId == destAccountId) null else destAccountId
    return copy(
        sentText = if (sentText.isEmpty()) amountText else sentText,
        sourceAccountId = source,
        destAccountId = dest,
        newDebts = this.newDebts.with(newDebts).keepOnly(source, dest),
        date = date ?: this.date,
        time = time ?: this.time,
        description = if (this.description.isEmpty()) description else this.description,
    )
}

/**
 * Whether a tab switch may take the target tab's state as its new baseline: only when neither tab holds changes.
 * Otherwise earlier edits on the target tab would be absorbed and the close prompt would be skipped.
 */
internal fun rebaseOnSwitch(leavingHasChanges: Boolean, targetHasChanges: Boolean): Boolean =
    !leavingHasChanges && !targetHasChanges

/** Keeps kind, account, date and event (batch entry usually shares them), clears the rest; the result is the new baseline. */
internal fun TransactionEditUiState.nextEntry(now: LocalTime): TransactionEditUiState = copy(
    amountText = "",
    selectedCategoryId = null,
    description = "",
    selectedTagIds = emptySet(),
    pendingTagNames = emptyList(),
    split = null,
    payment = null,
    time = now.withSecond(0).withNano(0),
    isOverflow = false,
    reassignmentInfo = null,
    alreadyRecorded = null,
    suggested = null,
    showOpeningOrderDialog = false,
    createAnother = false,
    savedAnotherCount = savedAnotherCount + 1,
).withBaseline()
