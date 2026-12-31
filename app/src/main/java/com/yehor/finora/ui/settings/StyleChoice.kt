package com.yehor.finora.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.BetaBadge
import com.yehor.finora.designsystem.component.input.LookPicture
import com.yehor.finora.designsystem.component.input.SegmentNote
import com.yehor.finora.designsystem.component.input.SegmentedPill
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.styleId
import com.yehor.finora.domain.model.StyleId

/** The second style is still being tried out: without this it is a style like the first. */
private const val SECOND_STYLE_IS_BETA = true

/** Which of its looks the app is drawn in. The new one spreads from the finger. */
@Composable
internal fun StyleSwitcher(selected: StyleId, onSelected: (StyleId) -> Unit) {
    val styles = listOf(StyleId.FINORA, StyleId.NOTHING)
    val first = stringResource(R.string.settings_style_first)
    val second = stringResource(R.string.settings_style_second)
    val beta = stringResource(R.string.settings_style_beta)
    SegmentedPill(
        options = listOf(first, second),
        selected = styles.indexOf(selected),
        onSelect = { onSelected(styles[it]) },
        descriptions = if (SECOND_STYLE_IS_BETA) listOf(first, "$second, $beta") else null,
        notes = listOf(null, secondNote(beta)),
        changesLook = true,
    )
}

/** The same choice as two pictures of the app side by side. */
@Composable
internal fun StylePictures(selected: StyleId, onSelected: (StyleId) -> Unit) {
    val second = stringResource(R.string.settings_style_second)
    val beta = stringResource(R.string.settings_style_beta)
    Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(FinoraSpacing.lg)) {
        LookPicture(
            StyleId.FINORA, stringResource(R.string.settings_style_first), selected == StyleId.FINORA, { onSelected(StyleId.FINORA) }, Modifier.weight(1f),
        )
        LookPicture(
            StyleId.NOTHING, second, selected == StyleId.NOTHING, { onSelected(StyleId.NOTHING) }, Modifier.weight(1f),
            spoken = if (SECOND_STYLE_IS_BETA) "$second, $beta" else second,
            note = secondNote(beta),
        )
    }
}

@Composable
private fun secondNote(beta: String) = SegmentNote(
    credit = stringResource(R.string.settings_style_credit),
    badge = if (SECOND_STYLE_IS_BETA) ({ BetaBadge(beta) }) else null,
)

/** The same outside of Settings: what is chosen is what the app is drawn in. */
@Composable
internal fun StyleSwitcher(viewModel: SettingsViewModel = hiltViewModel()) = StyleSwitcher(MaterialTheme.styleId, viewModel::onStyleSelected)

/** The first row of Settings. */
@Composable
internal fun StyleRow(selected: StyleId, onSelected: (StyleId) -> Unit) {
    SwitcherRow(AppIcons.Style, stringResource(R.string.settings_style)) { StyleSwitcher(selected, onSelected) }
    FinoraDivider(start = ListRowIconInset, end = ListRowInset)
}

/** That row in the look it is drawn in, for the guide's drawn Settings. */
@Composable
internal fun StyleRowPicture() = StyleRow(MaterialTheme.styleId) {}

/** The pictures with the look they are drawn in chosen, for the same drawn Settings. */
@Composable
internal fun StylePicturesPicture() = StylePictures(MaterialTheme.styleId) {}
