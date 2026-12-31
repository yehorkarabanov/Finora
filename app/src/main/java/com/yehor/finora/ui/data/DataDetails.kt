package com.yehor.finora.ui.data

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import com.yehor.finora.R
import com.yehor.finora.designsystem.catalog.DotsSheetPreview
import com.yehor.finora.designsystem.chart.LinePart
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.display.figureAir
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.nothing.dots.DotLine
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.mark
import com.yehor.finora.domain.dataio.DataSummary
import com.yehor.finora.ui.common.compactRangeLabel
import com.yehor.finora.ui.common.unbreakable
import java.time.LocalDate
import java.time.ZoneId

/** The size of the database as the phone writes sizes, on one line. */
@Composable
internal fun databaseSize(summary: DataSummary): String = Formatter.formatFileSize(LocalContext.current, summary.databaseBytes).unbreakable()

/** What only somebody who looks for it wants to know about the data. */
@Composable
internal fun DataDetailsSheet(summary: DataSummary?, appVersion: String, onDismiss: () -> Unit) =
    FinoraSheet(onDismiss) { DataDetails(summary, appVersion) }

/** For how long there are records, and four numbers. A [summary] that is still being read has no numbers yet. */
@Composable
internal fun DataDetails(summary: DataSummary?, appVersion: String) {
    SheetHeader(stringResource(R.string.data_details))
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = FinoraSpacing.xxl)) {
        if (summary != null) {
            val period = remember(summary) { summary.recordedPeriod(ZoneId.systemDefault()) }
            if (period != null) Recorded(period) else Text(
                stringResource(R.string.data_period_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val none = "–"
        SmallFigures(
            listOf(
                SmallFigure(summary?.let { databaseSize(it) } ?: none, stringResource(R.string.data_details_database), stringResource(R.string.data_database_size)),
                SmallFigure(summary?.schedules?.toString() ?: none, stringResource(R.string.data_details_schedules), stringResource(R.string.data_schedules)),
                SmallFigure(summary?.schemaVersion?.toString() ?: none, stringResource(R.string.data_details_schema), stringResource(R.string.data_schema_version)),
                SmallFigure(appVersion, stringResource(R.string.data_details_version), stringResource(R.string.data_app_version)),
            ),
            Modifier.padding(top = FinoraSpacing.xxl),
        )
    }
}

/** Dots of the line; the last of them is the last day. */
private const val DAYS_LINE_DOTS = 28

/** The number of days in dots, and the line from the first of them to the last. */
@Composable
private fun Recorded(period: RecordedPeriod) {
    val scheme = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    val days = period.days
    val label = stringResource(R.string.data_details_recorded)
    val spoken = "$label: " + pluralStringResource(R.plurals.date_range_days, days, days)
    Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken }) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        Row(Modifier.figureAir(), Arrangement.spacedBy(FinoraSpacing.sm)) {
            // The word stands on the line that the dots end at. A long number gives way to it and gets smaller.
            MainFigure(
                days.toString(), FigureSize.Hero, MaterialTheme.typography.headlineMedium, scheme.onSurface,
                Modifier.weight(1f, fill = false).alignBy { it.measuredHeight },
            )
            Text(pluralStringResource(R.plurals.data_details_days, days), Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyLarge)
        }
    }
    DotLine(
        listOf(LinePart("days", DAYS_LINE_DOTS - 1.0, scheme.onSurface), LinePart("last", 1.0, MaterialTheme.mark)),
        Modifier.padding(top = FinoraSpacing.sm),
        dots = DAYS_LINE_DOTS,
    )
    val range = compactRangeLabel(period.from, period.to, locale)
    FlowRow(
        Modifier.fillMaxWidth().padding(top = FinoraSpacing.sm).clearAndSetSemantics { contentDescription = range },
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Large dates that would touch stand under each other.
        listOf(period.from, period.to).distinct().forEachIndexed { index, day ->
            Text(compactRangeLabel(day, day, locale), if (index == 0) Modifier.padding(end = FinoraSpacing.lg) else Modifier, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        }
    }
}

internal fun sampleDetails(from: LocalDate?, to: LocalDate?): DataSummary {
    fun at(day: LocalDate) = day.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    return DataSummary(
        accounts = 4, activeAccounts = 3, transactions = 128, transfers = 12, categories = 24, tags = 6, schedules = 3,
        firstOperationAt = from?.let(::at), lastOperationAt = to?.let(::at), databaseBytes = 120_000L, schemaVersion = 7,
    )
}

private val PreviewFirst = LocalDate.of(2025, 9, 4)
private val PreviewLast = LocalDate.of(2026, 6, 9)

@Composable
private fun DetailsPreview(dark: Boolean, from: LocalDate? = PreviewFirst, to: LocalDate? = PreviewLast, fontScale: Float = 1f) =
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
        DotsSheetPreview(dark) { DataDetails(sampleDetails(from, to), "1.0") }
    }

@Preview(widthDp = 360, heightDp = 400, name = "Data details light")
@Composable
private fun DataDetailsLightPreview() = DetailsPreview(dark = false)

@Preview(widthDp = 360, heightDp = 400, name = "Data details dark")
@Composable
private fun DataDetailsDarkPreview() = DetailsPreview(dark = true)

@Preview(widthDp = 360, heightDp = 240, name = "Data details without operations")
@Composable
private fun DataDetailsEmptyPreview() = DetailsPreview(dark = false, from = null, to = null)

@Preview(widthDp = 320, heightDp = 400, name = "Data details, one day on a narrow phone")
@Composable
private fun DataDetailsOneDayPreview() = DetailsPreview(dark = true, to = PreviewFirst)

@Preview(widthDp = 320, heightDp = 640, name = "Data details, many years in large text")
@Composable
private fun DataDetailsLargeTextPreview() = DetailsPreview(dark = false, from = LocalDate.of(1996, 12, 24), fontScale = 2f)
