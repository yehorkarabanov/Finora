package com.yehor.finora.ui.operations

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.theme.FinoraSpacing

// Shared pieces of the per-dimension filter sheets (categories, tags).

/** Show a search field once a list is longer than this. */
internal const val FILTER_SEARCH_THRESHOLD = 10

/**
 * The sheet's footer, laid out like the main filter sheet's: "Reset" on the left, the primary action on
 * the right. These sheets apply changes immediately, so the primary action is "Done" and only dismisses.
 */
@Composable
internal fun FilterSheetFooter(onReset: () -> Unit, resetEnabled: Boolean, onDone: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = FinoraSpacing.sm, bottom = FinoraSpacing.lg),
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextAction(stringResource(R.string.filter_reset), onClick = onReset, enabled = resetEnabled)
        PrimaryButton(
            text = stringResource(R.string.selector_done),
            onClick = onDone,
            modifier = Modifier.weight(1f),
        )
    }
}
