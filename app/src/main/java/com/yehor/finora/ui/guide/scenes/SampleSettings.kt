package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.sheet.rememberCurrencyLabel
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.model.ThemeMode
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.ui.analytics.capitalized
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.settings.SettingsThemeBlock

/** The row of the currency everything is shown in, on [SettingsWith]. */
internal const val SETTINGS_CURRENCY_ANCHOR = "settings:currency"

/** The part of [SettingsWith] about the currency, to scroll to. */
internal const val SETTINGS_CURRENCY_PART_ANCHOR = "settings:currencyPart"

/**
 * Settings from the top down to the [currency], then the [sections] a chapter is about. [to] is the part to scroll to
 * when they would be below the fold.
 */
@Composable
internal fun GuideScene.SettingsWith(currency: Currency = Eur, to: String? = null, sections: @Composable ColumnScope.() -> Unit) {
    MoreScreen(stringResource(R.string.settings_title)) {
        ScenePage(to, below = FinoraSpacing.lg) { SettingsParts(currency, sections) }
    }
}

@Composable
private fun GuideScene.SettingsParts(currency: Currency, sections: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg)) {
        SampleSection(stringResource(R.string.settings_section_appearance)) {
            GroupedCard(Modifier.fillMaxWidth()) {
                SettingsThemeBlock(ThemeMode.SYSTEM, {})
                FinoraDivider(start = ListRowInset, end = ListRowInset)
                NavigationRow(
                    AppIcons.Language,
                    stringResource(R.string.settings_language),
                    {},
                    subtitle = stringResource(R.string.settings_language_system) + " · " + ownLanguage(),
                )
            }
        }
        SampleSection(stringResource(R.string.settings_section_currency), Modifier.anchor(SETTINGS_CURRENCY_PART_ANCHOR)) {
            GroupedCard(Modifier.fillMaxWidth()) {
                NavigationRow(
                    AppIcons.Currency,
                    stringResource(R.string.settings_display_currency),
                    {},
                    Modifier.anchor(SETTINGS_CURRENCY_ANCHOR),
                    subtitle = rememberCurrencyLabel()(currency),
                )
            }
            Text(
                stringResource(R.string.settings_display_currency_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = FinoraSpacing.xs),
            )
        }
        sections()
    }
}

/** The app's language by its own name. */
@Composable
private fun ownLanguage(): String {
    val locale = LocalConfiguration.current.locales[0]
    return locale.getDisplayLanguage(locale).capitalized(locale)
}

/** A titled part of Settings or Data. */
@Composable
internal fun SampleSection(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
        SectionHeader(title)
        content()
    }
}
