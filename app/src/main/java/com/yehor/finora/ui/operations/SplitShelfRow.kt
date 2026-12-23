package com.yehor.finora.ui.operations

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.display.WarningLine
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.split.ResolvedSplit
import com.yehor.finora.ui.accounts.shortAmount
import com.yehor.finora.ui.common.isLargeText
import com.yehor.finora.ui.common.shortWithSymbol

/**
 * The last row of an expense's details: who it is shared with and what is mine. It says itself what needs a look or stops
 * the save, so the sheet doesn't have to be opened to find out.
 */
@Composable
internal fun SplitShelfRow(
    row: SplitRowState,
    people: List<PickableAccount>,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
    /** The expense form's words by default: what is shared there is shared once it is saved. */
    label: String = stringResource(if (row is SplitRowState.Shared || row == SplitRowState.FromDebt) R.string.split_row_done else R.string.split_row),
) {
    when (row) {
        SplitRowState.Hidden -> Unit
        SplitRowState.NoAmount -> ShelfRow(
            icon = { ShelfIcon(AppIcons.People) },
            label = label,
            onClick = null,
            supporting = stringResource(R.string.split_needs_amount),
        )
        SplitRowState.Empty -> ShelfRow(
            icon = { ShelfIcon(AppIcons.People) },
            label = label,
            onClick = onOpen,
            trailing = { ShelfValue(stringResource(R.string.split_with_whom), color = MaterialTheme.colorScheme.primary) },
        )
        SplitRowState.FromDebt -> ShelfRow(
            icon = { ShelfIcon(AppIcons.People) },
            label = label,
            onClick = null,
            supporting = stringResource(R.string.split_from_debt),
            supportingIsError = true,
            below = { TextAction(stringResource(R.string.split_remove), onRemove, Modifier.padding(start = ShelfContentInset)) },
        )
        is SplitRowState.Shared -> SharedRow(label, row.split, people, onOpen)
    }
}

@Composable
private fun SharedRow(label: String, split: ResolvedSplit, people: List<PickableAccount>, onOpen: () -> Unit) {
    val names = people.associate { it.account.id to it.account.name }
    val mine = stringResource(R.string.split_my_share_value, split.mine.format())
    val others = split.sharing.joinToString(" · ") { "${names[it.accountId]} ${shortAmount(it.share.amountMinor, it.share.currency, signed = false)}" }
    // Beside a large label there is no room for the value.
    val largeText = isLargeText()
    ShelfRow(
        icon = { RoundIcon(AppIcons.People, MaterialTheme.colorScheme.primary) },
        label = label,
        onClick = onOpen,
        supporting = if (largeText) listOf(mine, others).filter { it.isNotEmpty() }.joinToString("\n") else others.ifEmpty { null },
        trailing = { if (!largeText) ShelfValue(mine) },
        below = {
            val errors = splitProblems(split, names)
            val warnings = splitWarnings(split, names)
            if (errors.isNotEmpty() || warnings.isNotEmpty()) {
                Column(Modifier.padding(start = ShelfContentInset, top = FinoraSpacing.xs), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
                    errors.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                    warnings.forEach { WarningLine(it) }
                }
            }
        },
    )
}

/** What stops the save. */
@Composable
private fun splitProblems(split: ResolvedSplit, names: Map<Long, String>): List<String> = buildList {
    split.excess?.let { add(stringResource(R.string.split_too_much, it.format())) }
    split.missingAmount?.let { add(stringResource(R.string.split_enter_recorded_for, names[it.accountId].orEmpty())) }
}

/** What was typed by hand and is out of date. */
@Composable
private fun splitWarnings(split: ResolvedSplit, names: Map<Long, String>): List<String> = buildList {
    if (split.mineStale) add(stringResource(R.string.split_not_recalculated, stringResource(R.string.split_me), shortWithSymbol(split.mine)))
    split.people.forEach { share ->
        val name = names[share.accountId].orEmpty()
        if (share.shareStale) add(stringResource(R.string.split_not_recalculated, name, shortWithSymbol(share.share)))
        val recorded = share.recorded
        if (share.recordedStale && recorded != null) add(stringResource(R.string.split_not_recalculated, name, shortWithSymbol(recorded)))
    }
}
