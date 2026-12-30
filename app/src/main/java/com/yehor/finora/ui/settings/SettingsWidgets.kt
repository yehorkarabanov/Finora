package com.yehor.finora.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.data.settings.LocaleResolution
import com.yehor.finora.data.update.ProjectLinks
import com.yehor.finora.data.update.UpdateStatus
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.button.SoftButton
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.display.labelDot
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.component.sheet.rememberCurrencyName
import com.yehor.finora.designsystem.component.widget.ActionSquare
import com.yehor.finora.designsystem.component.widget.WidgetRow
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.model.ThemeMode
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.settings.AppLanguage

// Settings as widgets. The guide's drawn Settings are made of the same.

/** How the app looks: the [styles] to choose from, and the theme under them. Another theme spreads from the finger. */
@Composable
internal fun LookCard(theme: ThemeMode, onTheme: (ThemeMode) -> Unit, styles: @Composable () -> Unit) = GroupedCard(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(FinoraSpacing.lg), Arrangement.spacedBy(FinoraSpacing.lg)) {
        styles()
        ThemeSwitcher(theme, onTheme, spreads = true, icons = true)
    }
}

/** The language, and the currency everything is shown in, picked by hand or by the app ([isAutomatic]). */
@Composable
internal fun LanguageAndCurrency(
    language: AppLanguage,
    onLanguage: () -> Unit,
    currency: Currency,
    isAutomatic: Boolean,
    onCurrency: () -> Unit,
    modifier: Modifier = Modifier,
    currencyModifier: Modifier = Modifier,
) {
    val asPhone = language == AppLanguage.SYSTEM
    val spoken = if (asPhone) LocaleResolution.resolvedSystemLanguage(LocalContext.current) else language
    val tint = MaterialTheme.colorScheme.onSurface
    WidgetRow(
        {
            ActionSquare(
                AppIcons.Language,
                stringResource(spoken.labelRes()),
                stringResource(if (asPhone) R.string.settings_language_as_phone else R.string.settings_language_own),
                tint,
                onLanguage,
                label = stringResource(R.string.settings_language),
            )
        },
        {
            ActionSquare(
                AppIcons.Currency,
                currency.code,
                if (isAutomatic) stringResource(R.string.settings_currency_automatic) else rememberCurrencyName()(currency),
                tint,
                onCurrency,
                currencyModifier,
                label = stringResource(R.string.settings_currency_short),
            )
        },
        modifier,
    )
}

/** Which version this is, whether there is a newer one, and whether the app looks for it by itself. */
@Composable
internal fun VersionCard(
    appVersion: String,
    update: UpdateStatus,
    onCheck: () -> Unit,
    onOpen: (url: String) -> Unit,
    onAutomaticChange: (Boolean) -> Unit,
) = GroupedCard(Modifier.fillMaxWidth()) {
    val scheme = MaterialTheme.colorScheme
    val newer = update.latest?.takeIf { update.showUpdate }?.toString()
    Row(
        // In line with the switch below: the round button is drawn 4dp inside its touch target.
        Modifier.padding(
            start = ListRowInset,
            end = if (newer != null) ListRowInset else ListRowInset - FinoraSpacing.xs,
            top = FinoraSpacing.lg,
            bottom = FinoraSpacing.sm,
        ),
        Arrangement.spacedBy(FinoraSpacing.md),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(FinoraSpacing.sm)) {
            MainFigure(appVersion, FigureSize.Pair, MaterialTheme.typography.titleLarge, scheme.onSurface)
            val style = MaterialTheme.typography.bodySmall
            if (newer != null) {
                Text(stringResource(R.string.settings_update_available, newer), Modifier.labelDot(scheme.error, style), scheme.onSurface, style = style)
            } else {
                Text(updateLine(update), color = scheme.onSurfaceVariant, style = style)
            }
        }
        if (newer != null) {
            SoftButton(stringResource(R.string.settings_update_open), onClick = { onOpen(ProjectLinks.releasePage(newer)) })
        } else {
            RoundIconButton(AppIcons.Refresh, stringResource(R.string.settings_version_check_action), onCheck, raised = true)
        }
    }
    SwitchRow(
        title = stringResource(R.string.settings_update_daily),
        checked = update.automaticChecksEnabled,
        onCheckedChange = onAutomaticChange,
    )
}

/** What the last look for a newer version said. */
@Composable
private fun updateLine(update: UpdateStatus): String {
    val latest = update.latest?.toString()
    return when {
        update.checking -> stringResource(R.string.settings_update_checking)
        !update.isReleaseBuild && latest != null -> stringResource(R.string.settings_update_dev, latest)
        !update.showResult -> stringResource(R.string.settings_update_unchecked)
        update.lastCheckFailed -> stringResource(R.string.settings_update_failed)
        latest != null -> stringResource(R.string.settings_update_latest)
        else -> stringResource(R.string.settings_update_unchecked)
    }
}

/** The two switches on one card, for the pictures of Settings. */
@Composable
internal fun SwitchesPicture(payments: Boolean = true, lock: Boolean = true, modifier: Modifier = Modifier, lockModifier: Modifier = Modifier) =
    GroupedCard(Modifier.fillMaxWidth()) {
        Column(modifier) { PaymentCaptureSectionContent(payments, asRow = true) {} }
        Column(lockModifier) { SecuritySectionContent(lock, canLock = true, asRow = true) {} }
    }
