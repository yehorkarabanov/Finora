package com.yehor.finora.ui.operations

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.list.ShelfContentInset
import com.yehor.finora.designsystem.component.list.ShelfIcon
import com.yehor.finora.designsystem.component.list.ShelfRow
import com.yehor.finora.designsystem.component.list.ShelfValue
import com.yehor.finora.designsystem.component.receipt.DetailsField
import com.yehor.finora.designsystem.component.receipt.DetailsKind
import com.yehor.finora.designsystem.component.receipt.FieldButton
import com.yehor.finora.designsystem.component.receipt.GroupPart
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.account.PickableAccount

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
                heading = stringResource(R.string.details_shared),
                group = split.sharing.map { groupPart(it.named(names)) } + GroupPart(stringResource(R.string.split_my_share), split.mine.format()),
            )
        }
    }
}

/** The "Split" row as a field of the form: optional until something is shared, and a button on a receipt while nothing is. */
@Composable
internal fun splitField(row: SplitRowState, people: List<PickableAccount>, onOpen: () -> Unit, onRemove: () -> Unit) = DetailsField(
    kind = if (row is SplitRowState.Shared || row == SplitRowState.FromDebt) DetailsKind.SPLIT else DetailsKind.EXTRA,
    button = if (row == SplitRowState.Empty) FieldButton(stringResource(R.string.split_row), AppIcons.People, onOpen) else null,
) { SplitShelfRow(row, people, onOpen, onRemove) }
