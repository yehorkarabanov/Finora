package com.yehor.finora.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.input.StepSlider
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.list.RowControl
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.component.sheet.SheetSurface
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.model.AnimationSettings
import com.yehor.finora.domain.model.Animations

/** How much of the app moves, in one line; it opens [AnimationsSheet]. */
@Composable
internal fun AnimationsRow(settings: AnimationSettings, onClick: () -> Unit) = NavigationRow(
    icon = AppIcons.Animations,
    title = stringResource(R.string.settings_animations),
    subtitle = if (settings.choice == Animations.ALL && settings.fewerBelow > 0) {
        stringResource(R.string.settings_animations_all_until, settings.fewerBelow)
    } else {
        stringResource(settings.choice.labelRes())
    },
    onClick = onClick,
)

/** All animations, fewer or none, and how low the battery makes them fewer. It stays open: the two belong together. */
@Composable
internal fun AnimationsSheet(settings: AnimationSettings, onChoice: (Animations) -> Unit, onFewerBelow: (Int) -> Unit, onDismiss: () -> Unit) =
    FinoraSheet(onDismiss) { AnimationsContent(settings, onChoice, onFewerBelow) }

@Composable
private fun AnimationsContent(settings: AnimationSettings, onChoice: (Animations) -> Unit, onFewerBelow: (Int) -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = FinoraSpacing.lg)) {
        SheetHeader(stringResource(R.string.settings_animations))
        GroupedCard(Modifier.fillMaxWidth()) {
            Animations.entries.forEachIndexed { index, choice ->
                if (index > 0) FinoraDivider(start = ListRowInset, end = ListRowInset)
                SelectableRow(
                    title = stringResource(choice.labelRes()),
                    selected = choice == settings.choice,
                    onClick = { onChoice(choice) },
                    control = RowControl.Radio,
                    subtitle = choice.noteRes()?.let { stringResource(it) },
                )
            }
        }
        // Follows the finger; what is stored comes back later.
        var level by rememberSaveable(settings.fewerBelow) { mutableIntStateOf(settings.fewerBelow) }
        val matters = settings.choice == Animations.ALL
        val says = if (level > 0) stringResource(R.string.settings_animations_battery, level) else stringResource(R.string.settings_animations_battery_never)
        Column(
            Modifier.padding(start = FinoraSpacing.xs, end = FinoraSpacing.xs, top = FinoraSpacing.lg).alpha(if (matters) 1f else FinoraAlpha.DISABLED),
            Arrangement.spacedBy(FinoraSpacing.xs),
        ) {
            Text(says, style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.settings_animations_saving), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            StepSlider(
                level,
                {
                    level = it
                    onFewerBelow(it)
                },
                AnimationSettings.HIGHEST_LEVEL, AnimationSettings.LEVEL_STEP, spoken = says, enabled = matters,
            )
        }
    }
}

private fun Animations.labelRes(): Int = when (this) {
    Animations.ALL -> R.string.settings_animations_all
    Animations.FEWER -> R.string.settings_animations_fewer
    Animations.OFF -> R.string.settings_animations_off
}

private fun Animations.noteRes(): Int? = when (this) {
    Animations.ALL -> null
    Animations.FEWER -> R.string.settings_animations_fewer_note
    Animations.OFF -> R.string.settings_animations_off_note
}

@Composable
private fun AnimationsPreview(dark: Boolean, settings: AnimationSettings) = PreviewTheme(dark) {
    SheetSurface { Column(Modifier.padding(horizontal = FinoraSpacing.xl)) { AnimationsContent(settings, {}, {}) } }
}

@Preview(showBackground = true)
@Composable
internal fun AnimationsDarkPreview() = AnimationsPreview(dark = true, AnimationSettings())

@Preview(showBackground = true)
@Composable
private fun AnimationsLightPreview() = AnimationsPreview(dark = false, AnimationSettings(Animations.FEWER))
