package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.navigation.Tab
import com.yehor.finora.ui.settings.SettingsThemeBlock

/** Settings from the top down to the currency, then the [section] a chapter is about. */
@Composable
internal fun GuideScene.SettingsWith(section: @Composable ColumnScope.() -> Unit) {
    SubScreen(stringResource(R.string.settings_title)) {
        SampleSection(stringResource(R.string.settings_section_appearance)) {
            GroupedCard(Modifier.fillMaxWidth()) {
                SettingsThemeBlock(ThemeMode.SYSTEM, {})
                FinoraDivider(start = ListRowInset, end = ListRowInset)
                NavigationRow(
                    AppIcons.Language,
                    stringResource(R.string.settings_language),
                    {},
                    subtitle = stringResource(R.string.settings_language_system),
                )
            }
        }
        SampleSection(stringResource(R.string.settings_section_currency)) {
            GroupedCard(Modifier.fillMaxWidth()) {
                NavigationRow(AppIcons.Currency, stringResource(R.string.settings_display_currency), {}, subtitle = rememberCurrencyLabel()(Eur))
            }
            Text(
                stringResource(R.string.settings_display_currency_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        section()
    }
    TabBar(Tab.DASHBOARD)
}

/** A titled part of Settings or Data. */
@Composable
internal fun SampleSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
        SectionHeader(title)
        content()
    }
}
