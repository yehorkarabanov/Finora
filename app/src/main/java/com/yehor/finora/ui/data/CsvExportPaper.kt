package com.yehor.finora.ui.data

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.button.trimTextAction
import com.yehor.finora.designsystem.component.input.SegmentedToggles
import com.yehor.finora.designsystem.component.list.ConditionRow
import com.yehor.finora.designsystem.component.list.ConditionRowInset
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.receipt.FileLine
import com.yehor.finora.designsystem.component.receipt.FilePaper
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.money.AmountSigns
import com.yehor.finora.domain.money.shownAmount
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.ExportLine
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.tag.TagMatchMode
import com.yehor.finora.ui.analytics.shortDate
import com.yehor.finora.ui.operations.categoryNames
import com.yehor.finora.ui.operations.dateLabel
import com.yehor.finora.ui.operations.namesInShort
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// The export in a look with widgets: the file itself on a paper, and under it the conditions.

/** The sheets that the rows and the paper open. */
internal class CsvExportOpens(
    val details: () -> Unit,
    val period: () -> Unit,
    val accounts: () -> Unit,
    val categories: () -> Unit,
    val tags: () -> Unit,
)

@Composable
internal fun ColumnScope.FileAndConditions(
    state: CsvExportUiState,
    zone: ZoneId,
    fileName: String,
    onFilterChange: (TransactionFilter) -> Unit,
    opens: CsvExportOpens,
    places: CsvExportPlaces,
) {
    val filter = state.filter
    ExportPaper(state, zone, fileName, opens.details)
    SegmentedToggles(
        ExportTypes.map { stringResource(it.exportLabelRes()) },
        ExportTypes.map { isTypeOn(filter.types, it) },
        onToggle = { onFilterChange(filter.copy(types = toggleType(filter.types, ExportTypes[it]))) },
        enabled = !state.isBusy,
        lockedState = stringResource(R.string.csv_export_type_locked),
    )
    GroupedCard(Modifier.fillMaxWidth()) { Conditions(state, opens, places) }
}

/** At the end of the top bar, in one line with the margin of the page. */
@Composable
internal fun ResetConditions(onReset: () -> Unit) =
    TextAction(stringResource(R.string.filter_reset), onReset, Modifier.padding(end = FinoraSpacing.sm).trimTextAction())

@Composable
private fun ExportPaper(state: CsvExportUiState, zone: ZoneId, fileName: String, onOpen: () -> Unit) {
    val count = state.summary.count.takeIf { state.isCounted }
    val empty = stringResource(R.string.csv_export_count_zero)
    val content = when (count) {
        null -> stringResource(R.string.csv_export_loading)
        0 -> empty
        else -> pluralStringResource(R.plurals.csv_export_rows, count, count)
    }
    FilePaper(
        name = fileName,
        count = count,
        unit = pluralStringResource(R.plurals.csv_export_unit, count ?: 0),
        lines = state.summary.lines.map { it.onPaper(zone) },
        empty = empty,
        spoken = "$fileName, $content",
        openLabel = stringResource(R.string.csv_export_details_open),
        onOpen = onOpen.takeIf { count != null && count > 0 },
    )
}

@Composable
private fun ExportLine.onPaper(zone: ZoneId) = FileLine(
    date = shortDate(Instant.ofEpochMilli(occurredAt).atZone(zone).toLocalDate(), LocalDate.now(zone), LocalConfiguration.current.locales[0]),
    name = if (type == OperationType.TRANSFER) stringResource(R.string.filter_type_transfers) else category ?: stringResource(R.string.picker_uncategorized),
    amount = amount?.let { shownAmount(it.amountMinor, it.currency, AmountSigns.LongMinus) }.orEmpty(),
)

@Composable
private fun Conditions(state: CsvExportUiState, opens: CsvExportOpens, places: CsvExportPlaces) {
    val filter = state.filter
    val enabled = !state.isBusy
    val all = stringResource(R.string.filter_type_all)

    val period = dateLabel(filter)
    ConditionRow(
        AppIcons.Calendar, stringResource(R.string.filter_period),
        value = period ?: stringResource(R.string.csv_export_all_time),
        chosen = period != null, onClick = opens.period, modifier = places.period, enabled = enabled,
    )
    ConditionLine()

    val noAccounts = filter.accountIds == TransactionFilter.NO_ACCOUNT
    val accounts = if (noAccounts) listOf(stringResource(R.string.filter_no_accounts_selected)) else state.accounts.filter { it.id in filter.accountIds }.map { it.name }
    ConditionRow(
        AppIcons.Account, stringResource(R.string.filter_accounts),
        value = namesOr(all, accounts, waits = !state.listsLoaded && filter.accountIds.isNotEmpty() && !noAccounts),
        chosen = accounts.isNotEmpty(), onClick = opens.accounts, modifier = places.accounts, enabled = enabled,
    )
    ConditionLine()

    val tree = remember(state.categories) { CategoryTree(state.categories) }
    val waits = !state.listsLoaded && filter.categoryIds.isNotEmpty()
    val categories = if (waits) emptyList() else categoryNames(filter, tree)
    ConditionRow(
        AppIcons.Category, stringResource(R.string.filter_categories),
        value = namesOr(all, categories, waits),
        chosen = categories.isNotEmpty(), onClick = opens.categories, enabled = enabled,
    )
    ConditionLine()

    val tags = state.tags.filter { it.id in filter.tagIds }.map { it.name }
    ConditionRow(
        AppIcons.Tag, stringResource(R.string.filter_tags),
        value = namesOr(stringResource(R.string.csv_export_any_tags), tags, waits = !state.listsLoaded && filter.tagIds.isNotEmpty()),
        chosen = tags.isNotEmpty(), onClick = opens.tags, enabled = enabled,
        note = if (tags.size > 1 && filter.tagMode == TagMatchMode.ALL) stringResource(R.string.csv_export_tags_at_once) else null,
    )
}

@Composable
private fun ConditionLine() = FinoraDivider(start = ConditionRowInset, end = FinoraSpacing.lg)

/** [names] in short, or [none] without any. Before the lists have loaded a condition [waits] for its names. */
@Composable
private fun namesOr(none: String, names: List<String>, waits: Boolean): String = when {
    waits -> stringResource(R.string.csv_export_loading)
    names.isEmpty() -> none
    else -> namesInShort(names)
}
