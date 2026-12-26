package com.yehor.finora.ui.events

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.RowControl
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.event.Event

/** Chooses the event of an expense, or none. Finished events are offered too: a late purchase opens them again. */
@Composable
internal fun EventPickerSheet(events: List<Event>, selectedId: Long?, onSelect: (Long?) -> Unit, onDismiss: () -> Unit) {
    FinoraSheet(onDismiss = onDismiss) {
        SheetHeader(stringResource(R.string.event_row))
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = FinoraSpacing.lg)) {
            GroupedCard(Modifier.fillMaxWidth()) {
                SelectableRow(stringResource(R.string.event_none), selectedId == null, { onSelect(null) }, control = RowControl.Radio)
                events.sortedByDescending { it.isOpen }.forEach { event ->
                    FinoraDivider(start = ListRowInset, end = ListRowInset)
                    SelectableRow(event.name, event.id == selectedId, { onSelect(event.id) }, control = RowControl.Radio, subtitle = if (event.isOpen) event.stateText { null } else stringResource(R.string.event_state_split))
                }
            }
        }
    }
}
