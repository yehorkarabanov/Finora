package com.yehor.finora.ui.data

import android.app.KeyguardManager
import android.content.Context
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.yehor.finora.R
import com.yehor.finora.data.cloudbackup.CloudBackup
import com.yehor.finora.data.cloudbackup.CloudBackupStatus
import com.yehor.finora.designsystem.component.display.ErrorNote
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.widget.SwitchTile
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.ui.common.openSecuritySettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class CloudBackupUiState(
    val status: CloudBackupStatus,
    /** Android encrypts the copy with the screen lock and makes none without it. */
    val phoneHasLock: Boolean = true,
)

@HiltViewModel
class CloudBackupViewModel @Inject constructor(
    private val backup: CloudBackup,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val _state = MutableStateFlow<CloudBackupUiState?>(null)

    /** Null until it is read. */
    val state: StateFlow<CloudBackupUiState?> = _state.asStateFlow()

    fun refresh() = change {}

    fun setEnabled(value: Boolean) = change { backup.setEnabled(value) }

    private fun change(block: () -> Unit) {
        viewModelScope.launch {
            _state.value = withContext(Dispatchers.IO) {
                block()
                CloudBackupUiState(backup.status(), context.phoneHasLock())
            }
        }
    }
}

internal fun Context.phoneHasLock(): Boolean = getSystemService(KeyguardManager::class.java).isDeviceSecure

/** The Google backup on the Data screen: the switch, what was copied last, and what is in the way. */
@Composable
fun CloudBackupSection(asTile: Boolean) = WithCloudBackup { state, onEnabledChange, onSetScreenLock ->
    CloudBackupContent(state, asTile, onEnabledChange, onSetScreenLock)
}

/** Draws [content] with how the Google backup is, once that is read. */
@Composable
internal fun WithCloudBackup(
    viewModel: CloudBackupViewModel = hiltViewModel(),
    content: @Composable (state: CloudBackupUiState, onEnabledChange: (Boolean) -> Unit, onSetScreenLock: () -> Unit) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // On every return: a copy may have been made, or a screen lock set.
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    state?.let { content(it, viewModel::setEnabled, context::openSecuritySettings) }
}

@Composable
internal fun CloudBackupContent(state: CloudBackupUiState, asTile: Boolean, onEnabledChange: (Boolean) -> Unit, onSetScreenLock: () -> Unit) {
    if (asTile) {
        Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
            GroupedCard(Modifier.fillMaxWidth()) {
                SwitchTile(
                    icon = AppIcons.Cloud,
                    title = stringResource(R.string.cloud_backup_title),
                    note = statusLine(state.status),
                    tint = MaterialTheme.colorScheme.onSurface,
                    checked = state.status.enabled,
                    onCheckedChange = onEnabledChange,
                )
                LockWarning(state, onSetScreenLock)
            }
            CloudBackupHelp(state.status)
        }
        return
    }
    TitledSection(stringResource(R.string.cloud_backup_title)) {
        GroupedCard(Modifier.fillMaxWidth()) {
            SwitchRow(
                title = stringResource(R.string.cloud_backup_switch),
                subtitle = statusLine(state.status),
                checked = state.status.enabled,
                onCheckedChange = onEnabledChange,
            )
            LockWarning(state, onSetScreenLock)
        }
        CloudBackupHelp(state.status)
    }
}

/** Without a screen lock there is no copy. */
@Composable
private fun LockWarning(state: CloudBackupUiState, onSetScreenLock: () -> Unit) {
    if (state.status.enabled && !state.phoneHasLock) {
        FinoraDivider(start = ListRowInset, end = ListRowInset)
        NavigationRow(
            icon = AppIcons.Warning,
            title = stringResource(R.string.cloud_backup_no_lock),
            subtitle = stringResource(R.string.cloud_backup_no_lock_action),
            tint = MaterialTheme.colorScheme.error,
            onClick = onSetScreenLock,
        )
    }
}

/** How the copy is made, or why it is not. */
@Composable
private fun CloudBackupHelp(status: CloudBackupStatus) {
    val under = Modifier.padding(horizontal = FinoraSpacing.xs)
    if (status.tooLarge) {
        TooLargeNote(under)
    } else {
        Text(
            stringResource(R.string.cloud_backup_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = under,
        )
    }
}

@Composable
internal fun TooLargeNote(modifier: Modifier) =
    ErrorNote(stringResource(R.string.cloud_backup_too_large_help), MaterialTheme.typography.bodySmall, modifier, centred = false)

@Composable
private fun statusLine(status: CloudBackupStatus): String {
    val context = LocalContext.current
    val copiedAt = status.copiedAt
    return when {
        !status.enabled -> stringResource(R.string.cloud_backup_off)
        copiedAt == null -> stringResource(R.string.cloud_backup_none_yet)
        else -> stringResource(
            R.string.cloud_backup_last,
            DateUtils.formatDateTime(
                context, copiedAt,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
            ),
            Formatter.formatShortFileSize(context, status.sizeBytes),
        )
    }
}

@Preview(showBackground = true)
@Composable
internal fun CloudBackupLightPreview() = CloudBackupPreview(dark = false, phoneHasLock = true)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412)
@Composable
private fun CloudBackupDarkPreview() = CloudBackupPreview(dark = true, phoneHasLock = false)

@Composable
private fun CloudBackupPreview(dark: Boolean, phoneHasLock: Boolean) {
    PreviewTheme(dark = dark) {
        val status = CloudBackupStatus(enabled = true, copiedAt = 1_766_545_920_000, sizeBytes = 460_000)
        CloudBackupContent(CloudBackupUiState(status, phoneHasLock), asTile = false, {}, {})
    }
}
