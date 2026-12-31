package com.yehor.finora.ui.events

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.SheetTotal
import com.yehor.finora.designsystem.component.display.TotalPlace
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.event.EventSplitPlan
import com.yehor.finora.domain.event.EventSplitPlanner
import com.yehor.finora.domain.event.Owed
import com.yehor.finora.domain.event.partsOf
import com.yehor.finora.domain.rate.RateTable

/** Why a [line] of the split page's result is what it is, before anything is written. After the split it is [OwedSheet]. */
@Composable
internal fun PlannedOwedSheet(plan: EventSplitPlan, line: Owed, onDismiss: () -> Unit) {
    FinoraSheet(onDismiss = onDismiss) {
        SheetHeader(line.text(), titleContent = { line.OwesTitle() })
        PlannedOwedContent(plan, line)
    }
}

/** The sheet's content without its window and title, for tests and previews. */
@Composable
internal fun PlannedOwedContent(plan: EventSplitPlan, line: Owed, modifier: Modifier = Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
        SheetTotal(stringResource(R.string.event_line_total), line.amount.format(), TotalPlace.Top)
        OwedPartsCard(plan.reasons.partsOf(line), line)
        if (!line.isMine) OwedNote(stringResource(R.string.event_owed_others))
        SheetTotal(stringResource(R.string.event_line_total), line.amount.format(), TotalPlace.Bottom)
    }
}

// ---- Previews ----

@Composable
private fun PlannedOwedPreview(dark: Boolean) = PreviewTheme(dark) {
    val event = previewEvent()
    val plan = EventSplitPlanner(event.people, RateTable.EMPTY).plan(event.purchases)
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        PlannedOwedContent(plan, plan.owed.first(), Modifier.padding(horizontal = FinoraSpacing.xl))
    }
}

@Preview(name = "Why Vadym will owe me · light", widthDp = 380)
@Composable
internal fun PlannedOwedLightPreview() = PlannedOwedPreview(false)

@Preview(name = "Why Vadym will owe me · dark", widthDp = 380)
@Composable
private fun PlannedOwedDarkPreview() = PlannedOwedPreview(true)
