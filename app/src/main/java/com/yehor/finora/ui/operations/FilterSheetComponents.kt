package com.yehor.finora.ui.operations

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.yehor.finora.designsystem.component.button.PrimaryButton
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yehor.finora.R

// Shared pieces of the per-dimension filter sheets (categories, tags).

internal val FilterRowRadius = 20.dp

/** Show a search field once a list is longer than this. */
internal const val FILTER_SEARCH_THRESHOLD = 10

/** The sheet's closing action; filters apply immediately, so this only dismisses. */
@Composable
internal fun FilterSheetDone(onDone: () -> Unit) {
    PrimaryButton(
        text = stringResource(R.string.selector_done),
        onClick = onDone,
        modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
    )
}
