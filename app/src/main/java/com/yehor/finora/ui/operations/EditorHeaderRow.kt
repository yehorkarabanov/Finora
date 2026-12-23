package com.yehor.finora.ui.operations

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.input.SegmentedPill
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing

/**
 * The header row shared by the transaction editor and the recurring form: ✕, the kind pill over [tabs]
 * and the optional [menu] (a spacer of its size keeps the pill centred when there is none). A [locked] kind
 * ignores taps on the other segments.
 */
@Composable
internal fun EditorHeaderRow(
    tabs: List<String>,
    selected: Int,
    locked: Boolean,
    onSelect: (Int) -> Unit,
    onClose: () -> Unit,
    menu: (@Composable () -> Unit)?,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton(AppIcons.Close, stringResource(R.string.navigate_back), onClose)
        SegmentedPill(
            options = tabs,
            selected = selected,
            onSelect = { if (!locked) onSelect(it) },
            enabled = !locked,
            modifier = Modifier.weight(1f).padding(horizontal = FinoraSpacing.sm),
        )
        if (menu != null) menu() else Spacer(Modifier.size(FinoraSize.touch))
    }
}
