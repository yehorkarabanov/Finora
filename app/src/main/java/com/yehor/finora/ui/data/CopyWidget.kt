package com.yehor.finora.ui.data

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.data.cloudbackup.CloudBackupStatus
import com.yehor.finora.designsystem.component.button.SoftButton
import com.yehor.finora.designsystem.component.display.labelDot
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.component.widget.WidgetRow
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.ui.operations.shortDateLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The copy of the data as a widget of Settings: the one at Google, and one in a file, both ways. */
@Composable
fun CopyWidget(viewModel: DataViewModel = hiltViewModel()) {
    val data by viewModel.state.collectAsStateWithLifecycle()
    val files = rememberBackupFiles(viewModel)
    WithCloudBackup { state, onEnabledChange, onSetScreenLock ->
        CopyWidgetContent(state, onEnabledChange, onSetScreenLock, files.save, files.bringBack, data.exportState, enabled = !data.isBusy)
    }
    RestoreSteps(data.restoreState, files, viewModel)
}

@Composable
internal fun CopyWidgetContent(
    state: CloudBackupUiState,
    onEnabledChange: (Boolean) -> Unit,
    onSetScreenLock: () -> Unit,
    onSave: () -> Unit,
    onBringBack: () -> Unit,
    export: ExportState = ExportState.Idle,
    /** False while a file is written or read. */
    enabled: Boolean = true,
) = GroupedCard(Modifier.fillMaxWidth()) {
    val inside = Modifier.padding(horizontal = ListRowInset)
    SwitchRow(
        title = stringResource(R.string.cloud_backup_title),
        subtitle = copyLine(state.status),
        checked = state.status.enabled,
        onCheckedChange = onEnabledChange,
        icon = AppIcons.Cloud,
    )
    // Android encrypts the copy with the screen lock and makes none without it.
    if (state.status.enabled && !state.phoneHasLock) {
        val style = MaterialTheme.typography.bodyMedium
        Row(inside, Arrangement.spacedBy(FinoraSpacing.sm), Alignment.CenterVertically) {
            Text(
                stringResource(R.string.cloud_backup_no_lock_short),
                Modifier.weight(1f).labelDot(MaterialTheme.colorScheme.error, style),
                MaterialTheme.colorScheme.onSurface,
                style = style,
            )
            SoftButton(stringResource(R.string.cloud_backup_no_lock_set), onSetScreenLock)
        }
    }
    if (state.status.tooLarge) TooLargeNote(inside.padding(bottom = FinoraSpacing.sm))
    WidgetRow(
        { SoftButton(stringResource(R.string.data_to_file), onSave, icon = AppIcons.Export, enabled = enabled, wide = true) },
        { SoftButton(stringResource(R.string.data_bring_back), onBringBack, icon = AppIcons.Archive, enabled = enabled, wide = true) },
        inside.padding(bottom = FinoraSpacing.sm),
    )
    ExportNote(export, divided = true)
}

/** "Today, 3:12 · 460 KB". The switch and the title over it say what it is about. */
@Composable
private fun copyLine(status: CloudBackupStatus): String {
    val context = LocalContext.current
    val copiedAt = status.copiedAt
    if (!status.enabled) return stringResource(R.string.cloud_backup_off)
    if (copiedAt == null) return stringResource(R.string.cloud_backup_not_made)
    val day = Instant.ofEpochMilli(copiedAt).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    val date = if (day < today.minusDays(1)) {
        DateUtils.formatDateTime(context, copiedAt, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)
    } else {
        shortDateLabel(day, today)
    }
    val time = DateUtils.formatDateTime(context, copiedAt, DateUtils.FORMAT_SHOW_TIME)
    return "$date, $time · ${Formatter.formatShortFileSize(context, status.sizeBytes)}"
}

/** The copy as it is most of the time, for the pictures of Settings. */
@Composable
internal fun CopyWidgetPicture(
    status: CloudBackupStatus = CloudBackupStatus(enabled = true, copiedAt = 1_766_545_920_000, sizeBytes = 460_000),
    phoneHasLock: Boolean = true,
) = CopyWidgetContent(CloudBackupUiState(status, phoneHasLock), {}, {}, {}, {})

@Preview(name = "Copy widget, light", showBackground = true)
@Composable
internal fun CopyWidgetLightPreview() = PreviewTheme(dark = false) { CopyWidgetPicture() }

@Preview(name = "Copy widget, no copy", showBackground = true)
@Composable
private fun CopyWidgetTroublePreview() = PreviewTheme(dark = true) {
    CopyWidgetPicture(CloudBackupStatus(enabled = true, copiedAt = null, sizeBytes = 0, tooLarge = true), phoneHasLock = false)
}
