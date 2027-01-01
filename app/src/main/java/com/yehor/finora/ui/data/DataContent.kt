package com.yehor.finora.ui.data

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.FinoraProgress
import com.yehor.finora.designsystem.component.display.FinoraSnackbarHost
import com.yehor.finora.designsystem.component.display.ProgressSize
import com.yehor.finora.designsystem.component.layout.PageScaffold
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.pageGap
import com.yehor.finora.designsystem.theme.pageMargin
import com.yehor.finora.designsystem.theme.widgets
import com.yehor.finora.domain.dataio.DataSummary
import com.yehor.finora.ui.common.mediumRangeLabel
import com.yehor.finora.ui.guide.PageGuide
import com.yehor.finora.ui.navigation.shellBottomPadding
import java.time.YearMonth
import java.time.ZoneId

@Composable
internal fun DataContent(
    state: DataUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onOpenCsvExport: () -> Unit,
    onDeleteAll: () -> Unit,
    /** The page is about to show the months. */
    onShowMonths: () -> Unit = {},
    /** A slot, because it has its own view model; as a tile among tiles, or with a title over it. */
    cloudBackupSection: @Composable (asTile: Boolean) -> Unit = {},
) {
    var showDetails by rememberSaveable { mutableStateOf(false) }
    if (MaterialTheme.widgets) LaunchedEffect(Unit) { onShowMonths() }
    PageScaffold(
        snackbarHost = { FinoraSnackbarHost(snackbarHostState, Modifier.padding(bottom = shellBottomPadding)) },
        topBar = {
            Column {
                TopBar(stringResource(R.string.data_title), onBack)
                PageGuide()
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = pageMargin, end = pageMargin, top = FinoraSpacing.sm, bottom = shellBottomPadding + FinoraSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(pageGap),
        ) {
            DataSections(state, onBackup, onRestore, onOpenCsvExport, onDeleteAll, cloudBackupSection, onOpenDetails = { showDetails = true })
        }
    }
    if (showDetails) DataDetailsSheet(state.summary, state.appVersion) { showDetails = false }
}

/** Where the hand of the guide goes on a picture of this page. */
internal class DataPlaces(
    val numbers: Modifier = Modifier,
    val ownCopy: Modifier = Modifier,
    val backup: Modifier = Modifier,
    val restore: Modifier = Modifier,
    val csv: Modifier = Modifier,
)

/** The page itself, one part under another in the column it is in. [exportNote] says how writing the copy goes. */
@Composable
internal fun DataSections(
    state: DataUiState,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onOpenCsvExport: () -> Unit,
    onDeleteAll: () -> Unit,
    cloudBackupSection: @Composable (asTile: Boolean) -> Unit,
    places: DataPlaces = DataPlaces(),
    /** Only from the tiles: a page without them says it all in its summary. */
    onOpenDetails: () -> Unit = {},
    exportNote: @Composable (divided: Boolean) -> Unit = { ExportNote(state.exportState, it) },
) {
    DataTop(state, cloudBackupSection, places.numbers)
    if (MaterialTheme.widgets) {
        DataTiles(state, onBackup, onRestore, onOpenCsvExport, onOpenDetails, onDeleteAll, places, exportNote)
        return
    }

    TitledSection(stringResource(R.string.data_backup_title), places.ownCopy) {
        GroupedCard(Modifier.fillMaxWidth()) {
            NavigationRow(
                icon = AppIcons.Data,
                title = stringResource(R.string.data_backup_button),
                enabled = !state.isBusy,
                onClick = onBackup,
                modifier = places.backup,
            )
            exportNote(true)
        }
    }

    TitledSection(stringResource(R.string.data_restore_title)) {
        GroupedCard(Modifier.fillMaxWidth()) {
            NavigationRow(
                icon = AppIcons.Archive,
                title = stringResource(R.string.data_restore_button),
                enabled = !state.isBusy,
                onClick = onRestore,
                modifier = places.restore,
            )
        }
    }

    TitledSection(stringResource(R.string.data_export_csv_title)) {
        GroupedCard(Modifier.fillMaxWidth()) {
            NavigationRow(
                icon = AppIcons.Export,
                title = stringResource(R.string.data_export_csv_button),
                enabled = !state.isBusy,
                onClick = onOpenCsvExport,
                modifier = places.csv,
            )
        }
    }

    TitledSection(stringResource(R.string.data_wipe_title)) {
        GroupedCard(Modifier.fillMaxWidth()) {
            NavigationRow(
                icon = AppIcons.Delete,
                title = stringResource(R.string.data_wipe_button),
                subtitle = stringResource(R.string.data_wipe_subtitle),
                tint = MaterialTheme.colorScheme.error,
                enabled = !state.isBusy,
                onClick = onDeleteAll,
            )
        }
    }
}

/** The upper part of the page: what there is in the app, and its copy at Google. */
@Composable
internal fun DataTop(state: DataUiState, cloudBackupSection: @Composable (asTile: Boolean) -> Unit, numbers: Modifier = Modifier) {
    val asTiles = MaterialTheme.widgets
    Box(numbers) {
        if (asTiles) DataFigures(state.summary, state.months) else DataSummaryCard(state.summary, state.appVersion)
    }
    cloudBackupSection(asTiles)
}

/** How writing the copy goes, on a card; [divided] from a row over it. */
@Composable
internal fun ExportNote(export: ExportState, divided: Boolean) {
    when (export) {
        is ExportState.Exporting -> DataStatus(divided) {
            FinoraProgress(size = ProgressSize.Small)
            Spacer(Modifier.width(FinoraSpacing.sm))
            Text(stringResource(R.string.data_backup_exporting))
        }
        is ExportState.Done -> BackupDoneNote(export.fileName, divided)
        is ExportState.Failed -> DataStatus(divided) {
            Icon(AppIcons.Error, null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(FinoraSpacing.sm))
            Text(stringResource(R.string.data_backup_failed, export.message), color = MaterialTheme.colorScheme.error)
        }
        ExportState.Idle -> Unit
    }
}

@Composable
private fun DataStatus(divided: Boolean, content: @Composable RowScope.() -> Unit) {
    if (divided) FinoraDivider(start = ListRowInset, end = ListRowInset)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Under the backup button once the file is written: its name, and that the file is not encrypted. */
@Composable
internal fun BackupDoneNote(fileName: String, divided: Boolean) = DataStatus(divided) {
    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Success, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(FinoraSpacing.sm))
            Text(stringResource(R.string.data_backup_done_title) + " ($fileName)", style = MaterialTheme.typography.titleSmall)
        }
        Text(
            stringResource(R.string.data_backup_notice),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DataSummaryCard(summary: DataSummary?, appVersion: String) {
    val context = LocalContext.current
    TitledSection(stringResource(R.string.data_summary_title)) {
        GroupedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(FinoraSpacing.lg), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
                if (summary != null) {
                    SummaryRow(stringResource(R.string.data_accounts), "${summary.accounts} (${summary.activeAccounts})")
                    SummaryRow(stringResource(R.string.data_transactions), summary.transactions.toString())
                    SummaryRow(stringResource(R.string.data_transfers), summary.transfers.toString())
                    SummaryRow(stringResource(R.string.data_categories), summary.categories.toString())
                    SummaryRow(stringResource(R.string.data_tags), summary.tags.toString())
                    SummaryRow(stringResource(R.string.data_schedules), summary.schedules.toString())

                    SummaryRow(stringResource(R.string.data_period), dataPeriod(summary))
                    SummaryRow(stringResource(R.string.data_database_size), Formatter.formatFileSize(context, summary.databaseBytes))
                    SummaryRow(stringResource(R.string.data_schema_version), summary.schemaVersion.toString())
                }
                SummaryRow(stringResource(R.string.data_app_version), appVersion)
            }
        }
    }
}

/** From the first operation to the last. */
@Composable
private fun dataPeriod(summary: DataSummary): String {
    val period = summary.recordedPeriod(ZoneId.systemDefault()) ?: return stringResource(R.string.data_period_empty)
    return mediumRangeLabel(period.from, period.to)
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Preview(name = "Data light", showBackground = true)
@Composable
internal fun DataContentLightPreview() = DataPreviewBody(dark = false)

@Preview(name = "Data dark", showBackground = true, backgroundColor = 0xFF0F1412)
@Composable
private fun DataContentDarkPreview() = DataPreviewBody(dark = true)

@Composable
private fun DataPreviewBody(dark: Boolean) {
    PreviewTheme(dark = dark) {
        DataContent(
            state = DataUiState(
                summary = DataSummary(
                    accounts = 4, activeAccounts = 3, transactions = 128, transfers = 12, categories = 24, tags = 6, schedules = 3,
                    firstOperationAt = null, lastOperationAt = null, databaseBytes = 120_000L, schemaVersion = 7,
                ),
                months = listOf(3, 0, 9, 14, 12, 18, 22, 17, 25, 8).mapIndexed { index, count -> MonthCount(YearMonth.of(2025, 9).plusMonths(index.toLong()), count) },
                appVersion = "1.0",
                exportState = ExportState.Done("finora-backup.db", 0L),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onBack = {},
            onBackup = {},
            onRestore = {},
            onOpenCsvExport = {},
            onDeleteAll = {},
        )
    }
}
