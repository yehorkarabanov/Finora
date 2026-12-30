package com.yehor.finora.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.BuildConfig
import com.yehor.finora.R
import com.yehor.finora.data.settings.LocaleResolution
import com.yehor.finora.data.update.ProjectLinks
import com.yehor.finora.data.update.UpdateStatus
import com.yehor.finora.designsystem.component.input.SegmentedPill
import com.yehor.finora.designsystem.component.layout.PageScaffold
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.RowControl
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.component.sheet.CurrencyPickerSheet
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.component.sheet.rememberCurrencyLabel
import com.yehor.finora.designsystem.component.widget.HalfPill
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.component.widget.WidgetRow
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalPreviewStyle
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.widgets
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.model.ThemeMode
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.settings.AppLanguage
import com.yehor.finora.ui.common.rememberUrlOpener
import com.yehor.finora.ui.data.CopyWidget
import com.yehor.finora.ui.data.CopyWidgetPicture
import com.yehor.finora.ui.navigation.shellBottomPadding

/** Whether Settings are widgets without titles over them, or titled sections. */
internal val settingsInWidgets: Boolean
    @Composable @ReadOnlyComposable get() = MaterialTheme.widgets

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenData: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SettingsContent(
        state = state,
        appVersion = BuildConfig.VERSION_NAME,
        onBack = onBack,
        onOpenData = onOpenData,
        onStyleSelected = viewModel::onStyleSelected,
        onThemeSelected = viewModel::onThemeSelected,
        onCurrencySelected = viewModel::onDisplayCurrencySelected,
        onLanguageSelected = viewModel::onLanguageSelected,
        onCheckForUpdates = viewModel::onCheckForUpdates,
        onAutomaticUpdateChecksChanged = viewModel::onAutomaticUpdateChecksChanged,
        ownSections = { inWidgets ->
            if (inWidgets) {
                CopyWidget()
                GroupedCard(Modifier.fillMaxWidth()) {
                    PaymentCaptureSection(asRow = true)
                    SecuritySection(asRow = true)
                }
            } else {
                PaymentCaptureSection()
                SecuritySection()
            }
        },
    )
}

@Composable
internal fun SettingsContent(
    state: SettingsUiState,
    appVersion: String,
    onBack: () -> Unit,
    onOpenData: () -> Unit,
    onStyleSelected: (StyleId) -> Unit,
    onThemeSelected: (ThemeMode) -> Unit,
    onCurrencySelected: (Currency) -> Unit,
    onLanguageSelected: (AppLanguage) -> Unit,
    onCheckForUpdates: () -> Unit,
    onAutomaticUpdateChecksChanged: (Boolean) -> Unit,
    /** A slot for the parts with view models of their own: titled sections, or widgets. */
    ownSections: @Composable (inWidgets: Boolean) -> Unit = {},
) {
    var showLanguageSheet by rememberSaveable { mutableStateOf(false) }
    var showCurrencySheet by rememberSaveable { mutableStateOf(false) }
    var showFeedbackSheet by rememberSaveable { mutableStateOf(false) }
    val openUrl = rememberUrlOpener()

    PageScaffold(
        topBar = { TopBar(stringResource(R.string.settings_title), onBack) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = FinoraSpacing.xl,
                    end = FinoraSpacing.xl,
                    top = FinoraSpacing.sm,
                    bottom = shellBottomPadding + FinoraSpacing.lg
                ),
            verticalArrangement = Arrangement.spacedBy(if (settingsInWidgets) WidgetGap else FinoraSpacing.lg),
        ) {
            if (settingsInWidgets) {
                LookCard(state.themeMode, onThemeSelected) { StylePictures(state.style, onStyleSelected) }
                LanguageAndCurrency(
                    state.language,
                    onLanguage = { showLanguageSheet = true },
                    state.displayCurrency,
                    state.displayCurrencyIsAutomatic,
                    onCurrency = { showCurrencySheet = true },
                )
                ownSections(true)
                WidgetRow(
                    { HalfPill(AppIcons.Data, stringResource(R.string.settings_data), onOpenData) },
                    { HalfPill(AppIcons.Feedback, stringResource(R.string.settings_feedback_short), onClick = { showFeedbackSheet = true }) },
                )
                VersionCard(appVersion, state.update, onCheckForUpdates, openUrl, onAutomaticUpdateChecksChanged)
            } else {
                AppearanceSection(
                    state.themeMode,
                    onThemeSelected,
                    state.language,
                    onLanguage = { showLanguageSheet = true },
                    spreads = state.style != StyleId.FINORA,
                ) { StyleRow(state.style, onStyleSelected) }

                CurrencySection(state.displayCurrency, state.displayCurrencyIsAutomatic, onClick = { showCurrencySheet = true })

                ownSections(false)

                TitledSection(stringResource(R.string.settings_section_data)) {
                    GroupedCard(Modifier.fillMaxWidth()) {
                        NavigationRow(
                            icon = AppIcons.Data,
                            title = stringResource(R.string.settings_data_title),
                            subtitle = stringResource(R.string.settings_data_subtitle),
                            onClick = onOpenData,
                        )
                    }
                }

                TitledSection(stringResource(R.string.settings_section_about)) {
                    GroupedCard(Modifier.fillMaxWidth()) {
                        val latest = state.update.latest
                        if (state.update.showUpdate && latest != null) {
                            NavigationRow(
                                icon = AppIcons.Update,
                                title = stringResource(R.string.settings_update_title),
                                subtitle = stringResource(R.string.settings_update_subtitle, latest.toString()),
                                onClick = { openUrl(ProjectLinks.releasePage(latest.toString())) },
                                onClickLabel = stringResource(R.string.settings_update_action),
                                trailingIcon = AppIcons.OpenExternal,
                            )
                            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                        }
                        NavigationRow(
                            icon = AppIcons.Info,
                            title = stringResource(R.string.settings_app_version),
                            subtitle = versionLine(appVersion, state.update),
                            onClick = onCheckForUpdates,
                            onClickLabel = stringResource(R.string.settings_version_check_action),
                            trailingIcon = AppIcons.Refresh,
                        )
                        FinoraDivider(start = ListRowInset, end = ListRowInset)
                        SwitchRow(
                            title = stringResource(R.string.settings_update_auto_check),
                            subtitle = stringResource(R.string.settings_update_auto_check_help),
                            checked = state.update.automaticChecksEnabled,
                            onCheckedChange = onAutomaticUpdateChecksChanged,
                        )
                        FinoraDivider(start = ListRowInset, end = ListRowInset)
                        NavigationRow(
                            icon = AppIcons.Feedback,
                            title = stringResource(R.string.settings_feedback_title),
                            subtitle = stringResource(R.string.settings_feedback_subtitle),
                            onClick = { showFeedbackSheet = true },
                            onClickLabel = stringResource(R.string.settings_feedback_action),
                        )
                    }
                }
            }
        }
    }

    if (showLanguageSheet) {
        SettingsLanguageSheet(
            selected = state.language,
            onSelect = {
                onLanguageSelected(it)
                showLanguageSheet = false
            },
            onDismiss = { showLanguageSheet = false },
        )
    }

    if (showFeedbackSheet) {
        FeedbackSheet(
            onOpen = { url ->
                showFeedbackSheet = false
                openUrl(url)
            },
            appVersion = appVersion,
            onDismiss = { showFeedbackSheet = false },
        )
    }

    if (showCurrencySheet) {
        CurrencyPickerSheet(
            currencies = state.availableCurrencies,
            selected = state.displayCurrency,
            recent = state.recentCurrencies,
            title = stringResource(R.string.settings_display_currency_choose),
            // On the page itself in a section; a widget has no room for it.
            note = if (settingsInWidgets) stringResource(R.string.settings_display_currency_help) else null,
            onSelect = {
                onCurrencySelected(it)
                showCurrencySheet = false
            },
            onDismiss = { showCurrencySheet = false },
        )
    }
}

/** "1.3.0 · Latest version", "1.3.0 · Couldn't check for updates", ... */
@Composable
private fun versionLine(appVersion: String, update: UpdateStatus): String {
    val latest = update.latest?.toString()
    return when {
        update.checking -> stringResource(R.string.settings_version_checking, appVersion)
        !update.isReleaseBuild && latest != null -> stringResource(R.string.settings_version_dev, appVersion, latest)
        !update.showResult -> stringResource(R.string.settings_version_unchecked, appVersion)
        update.showUpdate -> appVersion // the "Update available" row above says the rest
        update.lastCheckFailed -> stringResource(R.string.settings_version_failed, appVersion)
        latest != null -> stringResource(R.string.settings_version_latest, appVersion)
        else -> stringResource(R.string.settings_version_unchecked, appVersion)
    }
}

@Composable
private fun FeedbackSheet(
    appVersion: String,
    onOpen: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val openLabel = stringResource(R.string.feedback_open_action)
    FinoraSheet(onDismiss = onDismiss) {
        SheetHeader(stringResource(R.string.feedback_sheet_title))
        GroupedCard(Modifier.fillMaxWidth()) {
            NavigationRow(
                icon = AppIcons.Bug,
                title = stringResource(R.string.feedback_bug_title),
                subtitle = stringResource(R.string.feedback_bug_subtitle),
                onClick = {
                    onOpen(
                        ProjectLinks.bugReport(
                            appVersion = appVersion,
                            android = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                            device = "${Build.MANUFACTURER} ${Build.MODEL}",
                        ),
                    )
                },
                onClickLabel = openLabel,
                trailingIcon = AppIcons.OpenExternal,
            )
            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            NavigationRow(
                icon = AppIcons.Idea,
                title = stringResource(R.string.feedback_idea_title),
                subtitle = stringResource(R.string.feedback_idea_subtitle),
                onClick = { onOpen(ProjectLinks.suggestion()) },
                onClickLabel = openLabel,
                trailingIcon = AppIcons.OpenExternal,
            )
            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            NavigationRow(
                icon = AppIcons.Feedback,
                title = stringResource(R.string.feedback_other_title),
                subtitle = stringResource(R.string.feedback_other_subtitle),
                onClick = { onOpen(ProjectLinks.chooseIssue()) },
                onClickLabel = openLabel,
                trailingIcon = AppIcons.OpenExternal,
            )
        }
        Text(
            stringResource(R.string.feedback_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = FinoraSpacing.xs, end = FinoraSpacing.xs, top = FinoraSpacing.sm, bottom = FinoraSpacing.lg),
        )
    }
}

/** How the app looks: what [style] draws, its theme and its language. With [spreads] another theme spreads from the finger. The guide's drawn Settings have this section and [CurrencySection] too. */
@Composable
internal fun AppearanceSection(
    theme: ThemeMode,
    onTheme: (ThemeMode) -> Unit,
    language: AppLanguage,
    onLanguage: () -> Unit,
    spreads: Boolean = false,
    style: @Composable () -> Unit = {},
) {
    TitledSection(stringResource(R.string.settings_section_appearance)) {
        GroupedCard(Modifier.fillMaxWidth()) {
            style()
            ThemeRow(theme, onTheme, spreads)
            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            NavigationRow(
                icon = AppIcons.Language,
                title = stringResource(R.string.settings_language),
                subtitle = if (language == AppLanguage.SYSTEM) {
                    stringResource(R.string.settings_language_system) + " · " +
                        stringResource(LocaleResolution.resolvedSystemLanguage(LocalContext.current).labelRes())
                } else {
                    stringResource(language.labelRes())
                },
                onClick = onLanguage,
            )
        }
    }
}

/** The currency everything is shown in, picked by hand or by the app ([isAutomatic]). */
@Composable
internal fun CurrencySection(
    currency: Currency,
    isAutomatic: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    rowModifier: Modifier = Modifier,
) {
    TitledSection(stringResource(R.string.settings_section_currency), modifier) {
        GroupedCard(Modifier.fillMaxWidth()) {
            val label = rememberCurrencyLabel()(currency)
            // "Automatic" goes in the value line: as a badge beside the title it wrapped the title.
            NavigationRow(
                icon = AppIcons.Currency,
                title = stringResource(R.string.settings_display_currency),
                subtitle = if (isAutomatic) stringResource(R.string.settings_display_currency_automatic_value, label) else label,
                onClick = onClick,
                modifier = rowModifier,
            )
        }
        Text(
            stringResource(R.string.settings_display_currency_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = FinoraSpacing.xs),
        )
    }
}

@Composable
private fun ThemeRow(selected: ThemeMode, onSelected: (ThemeMode) -> Unit, spreads: Boolean) =
    SwitcherRow(AppIcons.Theme, stringResource(R.string.settings_theme)) { ThemeSwitcher(selected, onSelected, spreads) }

/** With [icons] the words are shorter. */
@Composable
internal fun ThemeSwitcher(selected: ThemeMode, onSelected: (ThemeMode) -> Unit, spreads: Boolean, icons: Boolean = false) {
    val modes = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)
    SegmentedPill(
        options = listOf(
            stringResource(if (icons) R.string.settings_theme_auto else R.string.settings_theme_system),
            stringResource(R.string.settings_theme_light),
            stringResource(R.string.settings_theme_dark),
        ),
        selected = modes.indexOf(selected),
        onSelect = { onSelected(modes[it]) },
        changesLook = spreads,
        icons = if (icons) listOf(AppIcons.ThemeSystem, AppIcons.ThemeLight, AppIcons.ThemeDark) else null,
    )
}

/** A setting whose few choices are all in sight, on a [switcher] below its name. */
@Composable
internal fun SwitcherRow(icon: ImageVector, title: String, switcher: @Composable () -> Unit) {
    Column(Modifier.padding(ListRowInset), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
            RoundIcon(icon, MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.bodyLarge)
        }
        switcher()
    }
}

internal fun AppLanguage.labelRes(): Int = when (this) {
    AppLanguage.SYSTEM -> R.string.settings_language_system
    AppLanguage.ENGLISH -> R.string.settings_language_english
    AppLanguage.RUSSIAN -> R.string.settings_language_russian
    AppLanguage.UKRAINIAN -> R.string.settings_language_ukrainian
}

@Composable
private fun SettingsLanguageSheet(
    selected: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
    onDismiss: () -> Unit,
) {
    val resolvedSystem = LocaleResolution.resolvedSystemLanguage(LocalContext.current)
    FinoraSheet(onDismiss = onDismiss) {
        SheetHeader(stringResource(R.string.settings_language_choose))
        GroupedCard(Modifier.fillMaxWidth().padding(bottom = FinoraSpacing.lg)) {
            AppLanguage.entries.forEachIndexed { index, lang ->
                if (index > 0) FinoraDivider(start = ListRowInset, end = ListRowInset)
                SelectableRow(
                    title = stringResource(lang.labelRes()),
                    selected = lang == selected,
                    onClick = { onSelect(lang) },
                    control = RowControl.None,
                    subtitle = if (lang == AppLanguage.SYSTEM) stringResource(resolvedSystem.labelRes()) else null,
                )
            }
        }
    }
}

@Composable
private fun SettingsPreviewBody(dark: Boolean, mode: ThemeMode) {
    PreviewTheme(dark = dark) {
        Surface(color = MaterialTheme.colorScheme.background) {
            val inspection = LocalInspectionMode.current
            SettingsContent(
                state = SettingsUiState(style = LocalPreviewStyle.current, themeMode = mode, language = if (dark) AppLanguage.RUSSIAN else AppLanguage.SYSTEM),
                appVersion = if (inspection) "1.0" else "",
                onBack = {},
                onOpenData = {},
                onStyleSelected = {},
                onThemeSelected = {},
                onCurrencySelected = {},
                onLanguageSelected = {},
                onCheckForUpdates = {},
                onAutomaticUpdateChecksChanged = {},
                ownSections = { inWidgets ->
                    if (inWidgets) {
                        CopyWidgetPicture()
                        SwitchesPicture()
                    }
                },
            )
        }
    }
}

@Preview(name = "Settings light", showBackground = true)
@Composable
internal fun SettingsContentLightPreview() = SettingsPreviewBody(dark = false, mode = ThemeMode.SYSTEM)

@Preview(name = "Settings dark", showBackground = true, backgroundColor = 0xFF0F1412)
@Composable
private fun SettingsContentDarkPreview() = SettingsPreviewBody(dark = true, mode = ThemeMode.DARK)
