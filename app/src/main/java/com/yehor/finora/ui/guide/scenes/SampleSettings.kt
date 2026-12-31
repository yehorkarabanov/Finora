package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.data.settings.LocaleResolution
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.model.ThemeMode
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.settings.AppLanguage
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.settings.AppearanceSection
import com.yehor.finora.ui.settings.CurrencySection
import com.yehor.finora.ui.settings.LanguageAndCurrency
import com.yehor.finora.ui.settings.LookCard
import com.yehor.finora.ui.settings.StylePicturesPicture
import com.yehor.finora.ui.settings.StyleRowPicture
import com.yehor.finora.ui.settings.settingsInWidgets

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
    if (settingsInWidgets) {
        Column(verticalArrangement = Arrangement.spacedBy(WidgetGap)) {
            LookCard(ThemeMode.SYSTEM, onTheme = {}) { StylePicturesPicture() }
            LanguageAndCurrency(
                shownLanguage(),
                onLanguage = {},
                currency,
                isAutomatic = false,
                onCurrency = {},
                Modifier.anchor(SETTINGS_CURRENCY_PART_ANCHOR),
                currencyModifier = Modifier.anchor(SETTINGS_CURRENCY_ANCHOR),
            )
            sections()
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg)) {
        AppearanceSection(ThemeMode.SYSTEM, onTheme = {}, shownLanguage(), onLanguage = {}) { StyleRowPicture() }
        CurrencySection(
            currency,
            isAutomatic = false,
            onClick = {},
            Modifier.anchor(SETTINGS_CURRENCY_PART_ANCHOR),
            rowModifier = Modifier.anchor(SETTINGS_CURRENCY_ANCHOR),
        )
        sections()
    }
}

/** The choice behind the language these words are in: "as the phone" unless the phone speaks another one. */
@Composable
private fun shownLanguage(): AppLanguage {
    val language = AppLanguage.fromTag(LocalConfiguration.current.locales[0].toLanguageTag())
    return if (language == LocaleResolution.resolvedSystemLanguage(LocalContext.current)) AppLanguage.SYSTEM else language
}
