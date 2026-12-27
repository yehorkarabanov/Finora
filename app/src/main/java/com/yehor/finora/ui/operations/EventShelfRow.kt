package com.yehor.finora.ui.operations

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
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
import com.yehor.finora.designsystem.icon.AppIcons

/** The "Event" row of an expense: whose purchase it is a part of. An expense that a split wrote only says so. */
@Composable
internal fun EventShelfRow(row: EventRowState, onOpen: () -> Unit, onRemove: () -> Unit) {
    val label = stringResource(R.string.event_row)
    val icon: @Composable () -> Unit = { ShelfIcon(AppIcons.Event) }
    when (row) {
        EventRowState.Hidden -> Unit
        EventRowState.None -> ShelfRow(
            icon,
            label,
            onClick = onOpen,
            trailing = { ShelfValue(stringResource(R.string.event_row_add), color = MaterialTheme.colorScheme.primary) },
        )
        is EventRowState.In -> ShelfRow(
            icon,
            label,
            onClick = onOpen,
            trailing = {
                ShelfValue(row.name)
                Icon(AppIcons.Next, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            },
        )
        is EventRowState.WrittenBy -> ShelfRow(
            icon,
            label,
            onClick = null,
            supporting = stringResource(R.string.event_row_written),
            trailing = { ShelfValue(row.name) },
        )
        EventRowState.FromDebt -> ShelfRow(
            icon,
            label,
            onClick = null,
            supporting = stringResource(R.string.event_from_debt),
            supportingIsError = true,
            below = { TextAction(stringResource(R.string.event_row_remove), onRemove, Modifier.padding(start = ShelfContentInset)) },
        )
    }
}
