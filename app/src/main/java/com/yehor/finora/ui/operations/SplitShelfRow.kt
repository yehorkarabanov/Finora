package com.yehor.finora.ui.operations

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.split.ResolvedSplit
import com.yehor.finora.ui.accounts.shortAmount
import com.yehor.finora.ui.common.isLargeText

/**
 * The last row of an expense's details: who it is shared with and what is mine. It says itself what needs a look or stops
 * the save, so the sheet doesn't have to be opened to find out.
 */
@Composable
internal fun SplitShelfRow(row: SplitRowState, people: List<PickableAccount>, onOpen: () -> Unit, onRemove: () -> Unit) {
    val label = stringResource(if (row is SplitRowState.Shared || row == SplitRowState.FromDebt) R.string.split_row_done else R.string.split_row)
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
            BillProblems(
                errors = billErrors(split, names, R.string.split_too_much, R.string.split_enter_recorded_for),
                warnings = billWarnings(split, stringResource(R.string.split_me), names),
            )
        },
    )
}
