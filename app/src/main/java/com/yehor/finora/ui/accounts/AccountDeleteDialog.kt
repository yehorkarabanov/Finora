package com.yehor.finora.ui.accounts

import android.icu.text.ListFormatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.dialog.FinoraAlert
import com.yehor.finora.designsystem.component.dialog.FinoraChoiceAlert
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountDeletion
import com.yehor.finora.domain.account.BalanceChange
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.ui.analytics.signedMoney

/**
 * Asks before an account is deleted. For an account with shares in other expenses it says that those stay and whose the
 * shares become. When anything outside the account changes, it says what, and offers the archive as a button; an archived
 * account has no use for that one.
 */
@Composable
internal fun AccountDeleteDialog(
    account: Account,
    deletion: AccountDeletion,
    scheduleCount: Int,
    onDelete: () -> Unit,
    onArchive: () -> Unit,
    onDismiss: () -> Unit,
) {
    val hasShares = deletion.keptExpenses > 0
    val offersArchive = account.status == AccountStatus.ACTIVE && (hasShares || deletion.balanceChanges.isNotEmpty())
    val body: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
            if (hasShares) ShareParagraphs(account, deletion) else TransactionParagraphs(deletion)
            if (offersArchive) AlertParagraph(stringResource(R.string.account_delete_archive_hint))
            if (scheduleCount > 0) AlertParagraph(pluralStringResource(R.plurals.account_delete_schedules, scheduleCount, scheduleCount))
        }
    }
    val delete = stringResource(R.string.action_delete)
    val title = if (hasShares) stringResource(R.string.account_delete_named_title, account.name) else stringResource(R.string.account_delete_title)
    if (offersArchive) {
        FinoraChoiceAlert(
            title = title,
            text = null,
            onDismiss = onDismiss,
            primaryLabel = delete,
            onPrimary = onDelete,
            secondaryLabel = stringResource(R.string.action_archive),
            onSecondary = onArchive,
            tertiaryLabel = stringResource(R.string.action_cancel),
            onTertiary = onDismiss,
            destructive = true,
            body = body,
        )
    } else {
        FinoraAlert(title = title, onConfirm = onDelete, onDismiss = onDismiss, confirmLabel = delete, destructive = true, body = body)
    }
}

@Composable
private fun ShareParagraphs(account: Account, deletion: AccountDeletion) {
    val locale = LocalConfiguration.current.locales[0]
    val shares = ListFormatter.getInstance(locale).format(deletion.sharesToMe.map { it.format() })
    AlertParagraph(
        pluralStringResource(R.plurals.account_delete_expenses_stay, deletion.keptExpenses, deletion.keptExpenses) + " " +
            stringResource(R.string.account_delete_share_to_me, account.name, shares),
    )
    val gone = buildList {
        if (deletion.deletedTransfers > 0) {
            add(pluralStringResource(R.plurals.account_delete_transfers, deletion.deletedTransfers, deletion.deletedTransfers))
        }
        if (deletion.deletedOther > 0) {
            add(pluralStringResource(R.plurals.account_delete_others, deletion.deletedOther, deletion.deletedOther))
        }
        if (deletion.deletedParts > 0) add(partsText(deletion))
        if (deletion.balanceChanges.isNotEmpty()) add(balanceChanges(deletion.balanceChanges))
    }
    if (gone.isNotEmpty()) AlertParagraph(gone.joinToString(" "))
}

@Composable
private fun TransactionParagraphs(deletion: AccountDeletion) {
    val count = deletion.deletedTransactions
    AlertParagraph(
        if (count == 0) stringResource(R.string.account_delete_body)
        else pluralStringResource(R.plurals.account_delete_body_with_transactions, count, count),
    )
    if (deletion.deletedParts > 0) AlertParagraph(partsText(deletion))
    if (deletion.deletedSplits > 0) {
        AlertParagraph(
            pluralStringResource(R.plurals.account_delete_shared, deletion.deletedSplits, deletion.deletedSplits) + " " +
                balanceChanges(deletion.balanceChanges),
        )
    } else if (deletion.balanceChanges.isNotEmpty()) {
        AlertParagraph(stringResource(R.string.balances_will_change) + " " + balanceChanges(deletion.balanceChanges))
    }
}

@Composable
private fun partsText(deletion: AccountDeletion): String =
    pluralStringResource(R.plurals.account_delete_parts, deletion.deletedParts, deletion.deletedParts)

/** "Main card: −50.00 zł, Anna: +20.00 zł." */
@Composable
private fun balanceChanges(changes: List<BalanceChange>): String =
    changes.map { stringResource(R.string.balance_change, it.account.name, signedMoney(it.money)) }.joinToString(postfix = ".")

/** Body paragraph of an alert, styled like [FinoraAlert]'s own `text`. */
@Composable
internal fun AlertParagraph(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
