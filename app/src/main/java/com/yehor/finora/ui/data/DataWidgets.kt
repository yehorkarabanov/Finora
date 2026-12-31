package com.yehor.finora.ui.data

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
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
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.widget.ActionSquare
import com.yehor.finora.designsystem.component.widget.WidgetRow
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.nothing.chart.MonthColumns
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.dataio.DataSummary
import com.yehor.finora.ui.analytics.bestPattern

/** Under the numbers and the Google copy: tiles for the copies, the export, and what else is known about the data. */
@Composable
internal fun DataTiles(
    state: DataUiState,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onOpenCsvExport: () -> Unit,
    onOpenDetails: () -> Unit,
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
        FinoraDivider(start = ListRowIconInset, end = ListRowInset)
        // It only shows something, so it does not wait for a copy that is being written.
        NavigationRow(
            icon = AppIcons.Info,
            title = stringResource(R.string.data_details),
            subtitle = state.summary?.let { stringResource(R.string.data_details_hint_size, databaseSize(it)) } ?: stringResource(R.string.data_details_hint),
            onClick = onOpenDetails,
        )
    }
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
    SmallFigures(
        listOf(
            SmallFigure(summary.accounts.toString(), stringResource(R.string.data_accounts)),
            SmallFigure(summary.transfers.toString(), stringResource(R.string.data_transfers)),
            SmallFigure(summary.categories.toString(), stringResource(R.string.data_categories)),
            SmallFigure(summary.tags.toString(), stringResource(R.string.data_tags)),
        ),
    )
}

/** A number in plain digits over its [label]. [spoken] is the whole name of it, where the label is only a part. */
internal class SmallFigure(val value: String, val label: String, val spoken: String? = null)

/** Several of them side by side, or in more rows where a word would not fit. */
@Composable
internal fun SmallFigures(figures: List<SmallFigure>, modifier: Modifier = Modifier) = EqualColumns(FinoraSpacing.sm, modifier.fillMaxWidth()) {
    figures.forEach { figure ->
        val reading = if (figure.spoken == null) Modifier.semantics(mergeDescendants = true) {}
        else Modifier.clearAndSetSemantics { contentDescription = "${figure.spoken}: ${figure.value}" }
        Column(reading) {
            Text(figure.value, style = MaterialTheme.typography.titleMedium)
            Text(figure.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
