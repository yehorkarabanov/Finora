package com.yehor.finora.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.BuildConfig
import com.yehor.finora.R
import com.yehor.finora.data.settings.LocaleResolution
import com.yehor.finora.data.update.ProjectLinks
import com.yehor.finora.data.update.UpdateStatus
import android.os.Build
import com.yehor.finora.designsystem.component.input.SegmentedPill
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.RowControl
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.component.sheet.CurrencyPickerSheet
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.component.sheet.rememberCurrencyLabel
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.model.ThemeMode
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.settings.AppLanguage
import com.yehor.finora.ui.navigation.shellBottomPadding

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
        onThemeSelected = viewModel::onThemeSelected,
        onCurrencySelected = viewModel::onDisplayCurrencySelected,
        onLanguageSelected = viewModel::onLanguageSelected,
        onCheckForUpdates = viewModel::onCheckForUpdates,
        onAutomaticUpdateChecksChanged = viewModel::onAutomaticUpdateChecksChanged,
    )
}

@Composable
internal fun SettingsContent(
    state: SettingsUiState,
    appVersion: String,
    onBack: () -> Unit,
    onOpenData: () -> Unit,
    onThemeSelected: (ThemeMode) -> Unit,
    onCurrencySelected: (Currency) -> Unit,
    onLanguageSelected: (AppLanguage) -> Unit,
    onCheckForUpdates: () -> Unit,
    onAutomaticUpdateChecksChanged: (Boolean) -> Unit,
) {
    var showLanguageSheet by rememberSaveable { mutableStateOf(false) }
    var showCurrencySheet by rememberSaveable { mutableStateOf(false) }
    var showFeedbackSheet by rememberSaveable { mutableStateOf(false) }
    val openUrl = rememberUrlOpener()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TopBar(stringResource(R.string.settings_title), onBack) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = FinoraSpacing.xl,
                    end = FinoraSpacing.xl,
                    top = FinoraSpacing.xs,
                    bottom = shellBottomPadding + FinoraSpacing.xxl
                ),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg),
        ) {
            SettingsSection(R.string.settings_section_appearance) {
                GroupedCard(Modifier.fillMaxWidth()) {
                    SettingsThemeBlock(state.themeMode, onThemeSelected)
                    FinoraDivider(start = ListRowInset, end = ListRowInset)
                    SettingsRow(
                        icon = AppIcons.Language,
                        title = stringResource(R.string.settings_language),
                        value = if (state.language == AppLanguage.SYSTEM) {
                            stringResource(R.string.settings_language_system) + " · " +
                                stringResource(LocaleResolution.resolvedSystemLanguage(LocalContext.current).labelRes())
                        } else {
                            stringResource(state.language.labelRes())
                        },
                        onClick = { showLanguageSheet = true },
                    )
                }
            }

            SettingsSection(R.string.settings_section_currency) {
                GroupedCard(Modifier.fillMaxWidth()) {
                    val label = rememberCurrencyLabel()(state.displayCurrency)
                    // "Automatic" goes in the value line: as a badge beside the title it wrapped the title.
                    SettingsRow(
                        icon = AppIcons.Currency,
                        title = stringResource(R.string.settings_display_currency),
                        value = if (state.displayCurrencyIsAutomatic) {
                            stringResource(R.string.settings_display_currency_automatic_value, label)
                        } else {
                            label
                        },
                        onClick = { showCurrencySheet = true },
                    )
                }
                Text(
                    stringResource(R.string.settings_display_currency_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = FinoraSpacing.xs),
                )
            }

            SettingsSection(R.string.settings_section_data) {
                GroupedCard(Modifier.fillMaxWidth()) {
                    SettingsRow(
                        icon = AppIcons.Data,
                        title = stringResource(R.string.settings_data_title),
                        value = stringResource(R.string.settings_data_subtitle),
                        onClick = onOpenData,
                    )
                }
            }

            SettingsSection(R.string.settings_section_about) {
                GroupedCard(Modifier.fillMaxWidth()) {
                    val latest = state.update.latest
                    if (
                        state.update.updateAvailable &&
                        latest != null &&
                        (state.automaticUpdateChecksEnabled || state.update.manualCheckRequested)
                    ) {
                        SettingsRow(
                            icon = AppIcons.Update,
                            title = stringResource(R.string.settings_update_title),
                            value = stringResource(R.string.settings_update_subtitle, latest.toString()),
                            onClick = { openUrl(ProjectLinks.releasePage(latest.toString())) },
                            onClickLabel = stringResource(R.string.settings_update_action),
                            trailingIcon = AppIcons.OpenExternal,
                        )
                        FinoraDivider(start = ListRowInset, end = ListRowInset)
                    }
                    SettingsRow(
                        icon = AppIcons.Info,
                        title = stringResource(R.string.settings_app_version),
                        value = versionLine(appVersion, state.update),
                        onClick = onCheckForUpdates,
                        onClickLabel = stringResource(R.string.settings_version_check_action),
                        trailingIcon = AppIcons.Refresh,
                    )
                    FinoraDivider(start = ListRowInset, end = ListRowInset)
                    SwitchRow(
                        title = stringResource(R.string.settings_update_auto_check),
                        subtitle = stringResource(R.string.settings_update_auto_check_help),
                        checked = state.automaticUpdateChecksEnabled,
                        onCheckedChange = onAutomaticUpdateChecksChanged,
                    )
                    FinoraDivider(start = ListRowInset, end = ListRowInset)
                    SettingsRow(
                        icon = AppIcons.Feedback,
                        title = stringResource(R.string.settings_feedback_title),
                        value = stringResource(R.string.settings_feedback_subtitle),
                        onClick = { showFeedbackSheet = true },
                        onClickLabel = stringResource(R.string.settings_feedback_action),
                    )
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
            onSelect = {
                onCurrencySelected(it)
                showCurrencySheet = false
            },
            onDismiss = { showCurrencySheet = false },
        )
    }
}

@Composable
private fun SettingsSection(titleRes: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
        SectionHeader(stringResource(titleRes), Modifier.semantics { heading() })
        content()
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    /** Shown only for a tappable row: a chevron opens a screen or sheet, `OpenExternal` the browser. */
    trailingIcon: ImageVector = AppIcons.Next,
) {
    ListRow(
        icon = { RoundIcon(icon, MaterialTheme.colorScheme.primary) },
        title = title,
        subtitle = value,
        trailing = {
            if (onClick != null) {
                Icon(trailingIcon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        modifier = Modifier.heightIn(min = 64.dp),
        onClick = onClick,
        onClickLabel = onClickLabel,
        role = if (onClick != null) Role.Button else null,
    )
}

/** "1.3.0 · Latest version", "1.3.0 · Couldn't check for updates", ... */
@Composable
private fun versionLine(appVersion: String, update: UpdateStatus): String {
    val latest = update.latest?.toString()
    return when {
        update.checking -> stringResource(R.string.settings_version_checking, appVersion)
        !update.isReleaseBuild && latest != null -> stringResource(R.string.settings_version_dev, appVersion, latest)
        update.updateAvailable -> appVersion // the "Update available" row above says the rest
        update.lastCheckFailed -> stringResource(R.string.settings_version_failed, appVersion)
        latest != null -> stringResource(R.string.settings_version_latest, appVersion)
        else -> stringResource(R.string.settings_version_unchecked, appVersion)
    }
}

/** Opens a URL in the browser; does nothing if the device has no app for it. */
@Composable
private fun rememberUrlOpener(): (String) -> Unit {
    val handler = LocalUriHandler.current
    return { url -> runCatching { handler.openUri(url) } }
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
            SettingsRow(
                icon = AppIcons.Bug,
                title = stringResource(R.string.feedback_bug_title),
                value = stringResource(R.string.feedback_bug_subtitle),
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
            FinoraDivider(start = ListRowInset, end = ListRowInset)
            SettingsRow(
                icon = AppIcons.Idea,
                title = stringResource(R.string.feedback_idea_title),
                value = stringResource(R.string.feedback_idea_subtitle),
                onClick = { onOpen(ProjectLinks.suggestion()) },
                onClickLabel = openLabel,
                trailingIcon = AppIcons.OpenExternal,
            )
            FinoraDivider(start = ListRowInset, end = ListRowInset)
            SettingsRow(
                icon = AppIcons.Feedback,
                title = stringResource(R.string.feedback_other_title),
                value = stringResource(R.string.feedback_other_subtitle),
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

@Composable
private fun SettingsThemeBlock(selected: ThemeMode, onSelected: (ThemeMode) -> Unit) {
    val modes = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)
    val labels = listOf(
        stringResource(R.string.settings_theme_system),
        stringResource(R.string.settings_theme_light),
        stringResource(R.string.settings_theme_dark),
    )
    Column(Modifier.padding(FinoraSpacing.lg), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
            RoundIcon(AppIcons.Theme, MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.bodyLarge)
        }
        SegmentedPill(
            options = labels,
            selected = modes.indexOf(selected),
            onSelect = { onSelected(modes[it]) },
        )
    }
}

private fun AppLanguage.labelRes(): Int = when (this) {
    AppLanguage.SYSTEM -> R.string.settings_language_system
    AppLanguage.ENGLISH -> R.string.settings_language_english
    AppLanguage.RUSSIAN -> R.string.settings_language_russian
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
        GroupedCard(Modifier.fillMaxWidth()) {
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
                state = SettingsUiState(themeMode = mode, language = if (dark) AppLanguage.RUSSIAN else AppLanguage.SYSTEM),
                appVersion = if (inspection) "1.0" else "",
                onBack = {},
                onOpenData = {},
                onThemeSelected = {},
                onCurrencySelected = {},
                onLanguageSelected = {},
                onCheckForUpdates = {},
                onAutomaticUpdateChecksChanged = {},
            )
        }
    }
}

@Preview(name = "Settings light", showBackground = true)
@Composable
private fun SettingsContentLightPreview() = SettingsPreviewBody(dark = false, mode = ThemeMode.SYSTEM)

@Preview(name = "Settings dark", showBackground = true, backgroundColor = 0xFF0F1412)
@Composable
private fun SettingsContentDarkPreview() = SettingsPreviewBody(dark = true, mode = ThemeMode.DARK)
