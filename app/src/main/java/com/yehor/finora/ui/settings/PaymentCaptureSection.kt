package com.yehor.finora.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.data.capture.PaymentCaptureSettings
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class PaymentCaptureViewModel @Inject constructor(private val settings: PaymentCaptureSettings) : ViewModel() {
    val enabled: StateFlow<Boolean> = settings.enabled
    fun hasAccess(): Boolean = settings.hasAccess()
    fun setEnabled(value: Boolean) = settings.setEnabled(value)
}

/** The switch for suggestions from Google Wallet. It is on only while Android lets Finora read notifications. */
@Composable
fun PaymentCaptureSection(asRow: Boolean = false, viewModel: PaymentCaptureViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    var hasAccess by remember { mutableStateOf(viewModel.hasAccess()) }
    var canNotify by remember { mutableStateOf(context.canNotify()) }
    var showSetup by rememberSaveable { mutableStateOf(false) }
    // Both are given in the phone's settings, so they are read again on every return.
    LifecycleResumeEffect(Unit) {
        hasAccess = viewModel.hasAccess()
        canNotify = context.canNotify()
        onPauseOrDispose { }
    }
    val askToNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        canNotify = granted
        // Refused twice, Android no longer asks: only its settings are left.
        if (!granted) context.openNotificationSettings()
    }

    PaymentCaptureSectionContent(
        enabled = enabled && hasAccess,
        onChange = { value ->
            viewModel.setEnabled(value)
            if (value && !(hasAccess && canNotify)) showSetup = true
        },
        asRow = asRow,
    )
    if (showSetup) {
        FinoraSheet(onDismiss = { showSetup = false }) {
            PaymentSetupContent(
                hasAccess = hasAccess,
                canNotify = canNotify,
                onGiveAccess = { context.openListenerSettings() },
                onAllowRestricted = { context.openAppSettings() },
                onAllowNotifications = { askToNotify.launch(Manifest.permission.POST_NOTIFICATIONS) },
                onDone = { showSetup = false },
            )
        }
    }
}

@Composable
internal fun PaymentCaptureSectionContent(enabled: Boolean, asRow: Boolean = false, onChange: (Boolean) -> Unit) {
    if (asRow) {
        SwitchRow(
            title = stringResource(R.string.payments_switch),
            subtitle = stringResource(R.string.payments_switch_note),
            checked = enabled,
            onCheckedChange = onChange,
            icon = AppIcons.Merchant,
        )
        return
    }
    TitledSection(stringResource(R.string.payments_section)) {
        GroupedCard(Modifier.fillMaxWidth()) {
            SwitchRow(
                title = stringResource(R.string.payments_switch),
                subtitle = stringResource(R.string.payments_switch_help),
                checked = enabled,
                onCheckedChange = onChange,
            )
        }
    }
}

@Composable
internal fun PaymentSetupContent(
    hasAccess: Boolean,
    canNotify: Boolean,
    onGiveAccess: () -> Unit,
    onAllowRestricted: () -> Unit,
    onAllowNotifications: () -> Unit,
    onDone: () -> Unit,
) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        SheetHeader(stringResource(R.string.payments_setup_title))
        Text(
            stringResource(R.string.payments_setup_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(FinoraSpacing.lg))
        GroupedCard(Modifier.fillMaxWidth()) {
            SetupStep(R.string.payments_setup_access, R.string.payments_setup_access_help, hasAccess, onGiveAccess)
            if (!hasAccess) {
                FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                SetupStep(R.string.payments_setup_restricted, R.string.payments_setup_restricted_help, done = false, onAllowRestricted)
            }
            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            SetupStep(R.string.payments_setup_notify, R.string.payments_setup_notify_help, canNotify, onAllowNotifications)
        }
        if (!hasAccess) {
            Spacer(Modifier.height(FinoraSpacing.sm))
            Text(
                stringResource(R.string.payments_setup_restricted_path),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(FinoraSpacing.lg))
        PrimaryButton(stringResource(R.string.payments_setup_done), onDone)
        Spacer(Modifier.height(FinoraSpacing.lg))
    }
}

/** A row that opens the phone's settings; once done it says so and has nothing to open. */
@Composable
private fun SetupStep(title: Int, help: Int, done: Boolean, onClick: () -> Unit) {
    NavigationRow(
        icon = if (done) AppIcons.Success else AppIcons.Settings,
        title = stringResource(title),
        subtitle = stringResource(if (done) R.string.payments_setup_allowed else help),
        onClick = onClick,
        tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        trailingIcon = if (done) AppIcons.Check else AppIcons.OpenExternal,
    )
}

private fun Context.canNotify(): Boolean =
    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

private fun Context.openFirst(vararg intents: Intent) {
    intents.firstOrNull { runCatching { startActivity(it) }.isSuccess }
}

private fun Context.openListenerSettings() = openFirst(
    Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, PaymentCaptureSettings.listener(this).flattenToString()),
    Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
)

private fun Context.openAppSettings() =
    openFirst(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))

private fun Context.openNotificationSettings() =
    openFirst(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))

@Preview(showBackground = true)
@Composable
internal fun PaymentSetupLightPreview() {
    PreviewTheme(dark = false) { PaymentSetupContent(hasAccess = false, canNotify = false, {}, {}, {}, {}) }
}

@Preview(showBackground = true)
@Composable
private fun PaymentSetupDarkPreview() {
    PreviewTheme(dark = true) { PaymentSetupContent(hasAccess = true, canNotify = true, {}, {}, {}, {}) }
}
