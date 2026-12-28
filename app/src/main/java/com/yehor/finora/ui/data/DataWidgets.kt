package com.yehor.finora.ui.data

import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.SecondaryButton
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.display.figureAir
import com.yehor.finora.designsystem.component.layout.EqualColumns
import com.yehor.finora.designsystem.component.layout.FigureCard
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.widget.ActionSquare
import com.yehor.finora.designsystem.component.widget.WidgetRow
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.nothing.chart.MonthColumns
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.dataio.DataSummary
import com.yehor.finora.ui.analytics.bestPattern

/** Under the numbers and the Google copy: tiles for the copies, the export, and small print. */
@Composable
internal fun DataTiles(
    state: DataUiState,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onOpenCsvExport: () -> Unit,
    onDeleteAll: () -> Unit,
    places: DataPlaces,
    exportNote: @Composable (divided: Boolean) -> Unit,
) {
    WidgetRow(
        start = {
            ActionSquare(
                AppIcons.Export, stringResource(R.string.data_backup_button), stringResource(R.string.data_backup_plain),
                MaterialTheme.colorScheme.onSurface, onBackup, places.backup, enabled = !state.isBusy,
            )
        },
        end = {
            ActionSquare(
                AppIcons.Archive, stringResource(R.string.data_restore_title), stringResource(R.string.data_restore_button),
                MaterialTheme.colorScheme.onSurface, onRestore, places.restore, enabled = !state.isBusy,
            )
        },
        modifier = places.ownCopy,
    )
    if (state.exportState != ExportState.Idle) GroupedCard(Modifier.fillMaxWidth()) { exportNote(false) }
    GroupedCard(Modifier.fillMaxWidth()) {
        NavigationRow(
            icon = AppIcons.Export,
            title = stringResource(R.string.data_export_csv_button),
            subtitle = stringResource(R.string.data_export_csv_hint),
            enabled = !state.isBusy,
            onClick = onOpenCsvExport,
            modifier = places.csv,
        )
    }
    SmallPrint(state.summary, state.appVersion)
    SecondaryButton(
        stringResource(R.string.data_wipe_button), onDeleteAll, Modifier.fillMaxWidth(),
        enabled = !state.isBusy, icon = AppIcons.Delete, destructive = true,
    )
}

/** How many operations there are, how many a month, and what else there is. */
@Composable
internal fun DataFigures(summary: DataSummary?, months: List<MonthCount>?) = FigureCard {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Text(stringResource(R.string.data_transactions), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        MainFigure(
            summary?.transactions?.toString() ?: "–", FigureSize.Hero, MaterialTheme.typography.headlineMedium, scheme.onSurface, Modifier.figureAir(),
        )
    }
    if (months == null || months.isNotEmpty()) Months(months.orEmpty())
    if (summary == null) return@FigureCard
    FinoraDivider(Modifier.padding(vertical = FinoraSpacing.md))
    val parts = listOf(
        summary.accounts to R.string.data_accounts,
        summary.transfers to R.string.data_transfers,
        summary.categories to R.string.data_categories,
        summary.tags to R.string.data_tags,
    )
    EqualColumns(FinoraSpacing.sm, Modifier.fillMaxWidth()) {
        parts.forEach { (count, label) ->
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(count.toString(), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Months(months: List<MonthCount>) {
    val locale = LocalConfiguration.current.locales[0]
    val labels = remember(months, locale) {
        val full = bestPattern(locale, "MMMyyyy")
        months.mapIndexedNotNull { index, (month) ->
            when {
                index == 0 || index == months.lastIndex -> index to month.atDay(1).format(full)
                month.monthValue == 1 -> index to month.year.toString()
                else -> null
            }
        }.toMap()
    }
    val counts = months.map { it.operations }
    val most = counts.maxOrNull() ?: 0
    MonthColumns(
        counts, labels,
        pluralStringResource(R.plurals.data_months_a11y, most, counts.minOrNull() ?: 0, most, counts.lastOrNull() ?: 0),
        Modifier.padding(top = FinoraSpacing.xs),
    )
}

/** What only somebody who looks for it wants to know. */
@Composable
private fun SmallPrint(summary: DataSummary?, appVersion: String) {
    val context = LocalContext.current
    val facts = listOfNotNull(
        summary?.let { R.string.data_period to dataPeriod(it) },
        summary?.let { R.string.data_schedules to it.schedules.toString() },
        summary?.let { R.string.data_database_size to Formatter.formatFileSize(context, it.databaseBytes) },
        summary?.let { R.string.data_schema_version to it.schemaVersion.toString() },
        R.string.data_app_version to appVersion,
    )
    Column(Modifier.padding(horizontal = FinoraSpacing.xs)) {
        facts.forEach { (label, value) ->
            Text(
                "${stringResource(label)}: $value",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
