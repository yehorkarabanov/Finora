package com.yehor.finora.ui.operations

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.split.ResolvedSplit

/**
 * The last row of an expense's details: who it is shared with and what is mine, or whose debts come on top of mine when
 * somebody else paid. It says itself what needs a look or stops the save, so the sheet doesn't have to be opened to find
 * out.
 */
@Composable
internal fun SplitShelfRow(
    row: SplitRowState,
    people: List<PickableAccount>,
    onOpen: () -> Unit,
    /** The expense form's words by default: what is shared there is shared once it is saved. */
    label: String = stringResource(if (row is SplitRowState.Shared) R.string.split_row_done else R.string.split_row),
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
        is SplitRowState.Transfer -> TransferRow(row.split, people, onOpen)
        is SplitRowState.Shared -> {
            val split = row.split
            val names = people.associate { it.account.id to it.account.name }
            BillShelfRow(
                icon = AppIcons.People,
                label = label,
                value = stringResource(R.string.split_my_share_value, split.mine.format()),
                parts = partsText(split.sharing.map { it.named(names) }),
                errors = billErrors(split, names, R.string.split_too_much, R.string.split_enter_recorded_for),
                warnings = billWarnings(split, stringResource(R.string.split_me), names),
                onOpen = onOpen,
            )
        }
    }
}

/** "Debt transfer" with what comes on top of my own debt, and whose it is. */
@Composable
private fun TransferRow(split: ResolvedSplit?, people: List<PickableAccount>, onOpen: () -> Unit) {
    val label = stringResource(R.string.debt_transfer)
    if (split == null) {
        ShelfRow(
            icon = { ShelfIcon(AppIcons.People) },
            label = label,
            onClick = onOpen,
            trailing = { ShelfValue(stringResource(R.string.debt_transfer_add), color = MaterialTheme.colorScheme.primary) },
        )
        return
    }
    val names = people.associate { it.account.id to it.account.name }
    BillShelfRow(
        icon = AppIcons.People,
        label = label,
        value = "+${(split.total - split.mine).format()}",
        parts = partsText(split.sharing.map { it.named(names) }),
        errors = billErrors(split, names, R.string.split_too_much, R.string.split_enter_recorded_for),
        warnings = billWarnings(split, stringResource(R.string.split_me), names),
        onOpen = onOpen,
    )
}
