package com.yehor.finora.ui.data

import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.Density
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.data.dataio.CsvExportResult
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.display.BannerTone
import com.yehor.finora.designsystem.component.display.StatusBanner
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.layout.PageScaffold
import com.yehor.finora.designsystem.component.layout.PillFlow
import com.yehor.finora.designsystem.component.list.ChipsRow
import com.yehor.finora.designsystem.component.list.DetailRow
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.RowChip
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.pageGap
import com.yehor.finora.designsystem.theme.pageMargin
import com.yehor.finora.designsystem.theme.widgets
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.dataio.BackupFileNames
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.ExportLine
import com.yehor.finora.domain.operation.ExportSummary
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.tag.Tag
import com.yehor.finora.domain.tag.TagMatchMode
import com.yehor.finora.ui.common.AccountSelection
import com.yehor.finora.ui.common.AccountsSheet
import com.yehor.finora.ui.navigation.shellBottomPadding
import com.yehor.finora.ui.operations.CategoryFilterSheet
import com.yehor.finora.ui.operations.DateFilterSheet
import com.yehor.finora.ui.operations.TagFilterSheet
import com.yehor.finora.ui.operations.dateLabel
import com.yehor.finora.ui.security.rememberFileLauncher
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun CsvExportScreen(
    onBack: () -> Unit,
    viewModel: CsvExportViewModel,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val zone = remember { ZoneId.systemDefault() }

    // The name on the screen is the one that is proposed; it has the date of today, also after a night in the background.
    var fileName by remember { mutableStateOf(BackupFileNames.csv(System.currentTimeMillis(), zone)) }
    LifecycleResumeEffect(zone) {
        fileName = BackupFileNames.csv(System.currentTimeMillis(), zone)
        onPauseOrDispose {}
    }
    val launcher = rememberFileLauncher(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        viewModel.exportCsv(uri, fileName, zone)
    }

    CsvExportContent(
        state = state,
        zone = zone,
        fileName = fileName,
        onBack = onBack,
        onFilterChange = viewModel::onFilterChange,
        onExport = { launcher.launch(fileName) },
    )
}

/** For the guide, which presses these rows. */
internal class CsvExportPlaces(val accounts: Modifier = Modifier, val period: Modifier = Modifier)

/**
 * Spec §6 (A2): type pills, one card of labelled filter rows with removable chips, the "In the file" summary
 * and a pinned Export button. Rows open the same sheets as the Transactions filter bar. In a look with widgets the page is
 * the file on a paper over its conditions ([FileAndConditions]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CsvExportContent(
    state: CsvExportUiState,
    zone: ZoneId,
    fileName: String,
    onBack: () -> Unit,
    onFilterChange: (TransactionFilter) -> Unit,
    onExport: () -> Unit,
    places: CsvExportPlaces = CsvExportPlaces(),
) {
    var dateSheetOpen by rememberSaveable { mutableStateOf(false) }
    var accountsSheetOpen by rememberSaveable { mutableStateOf(false) }
    var categorySheetOpen by rememberSaveable { mutableStateOf(false) }
    var tagSheetOpen by rememberSaveable { mutableStateOf(false) }
    var detailsSheetOpen by rememberSaveable { mutableStateOf(false) }

    val filter = state.filter
    val busy = state.isBusy
    val count = state.summary.count
    val onPaper = MaterialTheme.widgets

    PageScaffold(
        topBar = {
            TopBar(stringResource(R.string.csv_export_title), onBack) {
                if (onPaper && filter.isActive) ResetConditions { if (!busy) onFilterChange(TransactionFilter()) }
            }
        },
        bottomBar = {
            PrimaryButton(
                text = when {
                    busy -> stringResource(R.string.csv_export_exporting)
                    onPaper -> stringResource(R.string.csv_export_action)
                    count == 0 -> stringResource(R.string.csv_export_button)
                    else -> pluralStringResource(R.plurals.csv_export_button_count, count, count)
                },
                onClick = onExport,
                enabled = !busy && count > 0,
                modifier = Modifier
                    // Zero while the shell bar is shown (the shell consumes the inset); the system inset otherwise.
                    .navigationBarsPadding()
                    .padding(horizontal = pageMargin)
                    .padding(top = FinoraSpacing.sm, bottom = FinoraSpacing.lg + shellBottomPadding),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = pageMargin,
                    end = pageMargin,
                    top = FinoraSpacing.sm,
                    bottom = FinoraSpacing.lg
                ),
            verticalArrangement = Arrangement.spacedBy(pageGap),
        ) {
            if (onPaper) {
                val opens = CsvExportOpens(
                    details = { detailsSheetOpen = true },
                    period = { dateSheetOpen = true },
                    accounts = { accountsSheetOpen = true },
                    categories = { categorySheetOpen = true },
                    tags = { tagSheetOpen = true },
                )
                FileAndConditions(state, zone, fileName, onFilterChange, opens, places)
            } else {
                TitledSection(
                    stringResource(R.string.csv_export_type),
                    actionLabel = if (filter.isActive) stringResource(R.string.filter_clear_all) else null,
                    onAction = if (filter.isActive) ({ if (!busy) onFilterChange(TransactionFilter()) }) else null,
                ) {
                    val lockedText = stringResource(R.string.csv_export_type_locked)
                    PillFlow {
                        ExportTypes.forEach { type ->
                            val active = isTypeOn(filter.types, type)
                            val locked = filter.types == setOf(type)
                            FilterPill(
                                label = stringResource(type.exportLabelRes()),
                                active = active,
                                leadingIcon = if (active) AppIcons.Check else null,
                                onClick = { if (!busy) onFilterChange(filter.copy(types = toggleType(filter.types, type))) },
                                modifier = if (locked) Modifier.semantics { stateDescription = lockedText } else Modifier,
                            )
                        }
                    }
                }

                GroupedCard(Modifier.fillMaxWidth()) {
                    FilterRows(
                        state = state,
                        onFilterChange = onFilterChange,
                        onOpenDate = { if (!busy) dateSheetOpen = true },
                        onOpenAccounts = { if (!busy) accountsSheetOpen = true },
                        onOpenCategories = { if (!busy) categorySheetOpen = true },
                        onOpenTags = { if (!busy) tagSheetOpen = true },
                        places = places,
                    )
                }

                FileRow(state.summary, zone, onOpen = { detailsSheetOpen = true }.takeIf { count > 0 })
            }

            state.exportResult?.let { result ->
                StatusBanner(
                    pluralStringResource(R.plurals.csv_export_saved, result.count, result.count, result.fileName),
                    icon = AppIcons.Success,
                )
            }
            state.errorMessage?.let { message ->
                StatusBanner(
                    stringResource(R.string.csv_export_failed, message),
                    tone = BannerTone.Error,
                    icon = AppIcons.Error,
                )
            }
        }
    }

    // The same sheets, wired the same way, as the Transactions filter bar (TransactionsScreen / FilterBar).
    if (dateSheetOpen) {
        DateFilterSheet(
            filter = filter,
            earliest = state.firstDate,
            onApply = { from, to -> onFilterChange(filter.copy(from = from, toExclusive = to)) },
            onDismiss = { dateSheetOpen = false },
        )
    }
    if (accountsSheetOpen) {
        val accountUniverse = state.accounts.map { it.id }
        AccountsSheet(
            accounts = state.accounts,
            layout = state.accountLayout,
            excluded = AccountSelection.fromFilterIds(filter.accountIds, accountUniverse),
            onChange = { onFilterChange(filter.copy(accountIds = AccountSelection.toFilterIds(it, accountUniverse))) },
            onDismiss = { accountsSheetOpen = false },
        )
    }
    if (categorySheetOpen) {
        CategoryFilterSheet(
            filter = filter,
            categories = state.categories,
            onFilterChange = onFilterChange,
            onDismiss = { categorySheetOpen = false },
        )
    }
    if (detailsSheetOpen && count > 0) {
        ExportDetailsSheet(
            summary = state.summary,
            zone = zone,
            onDismiss = { detailsSheetOpen = false })
    }
    if (tagSheetOpen) {
        TagFilterSheet(
            filter = filter,
            tags = state.tags,
            usage = state.tagUsage,
            onFilterChange = onFilterChange,
            onDismiss = { tagSheetOpen = false },
        )
    }
}

/** What the file will have in it, on one line. The sheet that [onOpen] shows spells every part out. */
@Composable
private fun FileRow(summary: ExportSummary, zone: ZoneId, onOpen: (() -> Unit)?) = TitledSection(stringResource(R.string.csv_export_in_file)) {
    val scheme = MaterialTheme.colorScheme
    GroupedCard(Modifier.fillMaxWidth()) {
        ListRow(
            icon = {
                RoundIcon(
                    AppIcons.Export,
                    tint = scheme.onSurfaceVariant,
                    container = scheme.surfaceContainerHighest,
                )
            },
            title = if (summary.count > 0) {
                pluralStringResource(R.plurals.csv_export_rows, summary.count, summary.count)
            } else {
                stringResource(R.string.csv_export_count_zero)
            },
            subtitle = summarySubtitle(summary, zone, LocalLocale.current.platformLocale, stringResource(R.string.csv_export_no_initial)),
            trailing = {},
            onClick = onOpen,
            onClickLabel = stringResource(R.string.csv_export_details_open),
            role = Role.Button,
        )
    }
}

/** Spec §6.4: Period, Accounts, Categories and Tags rows; each chip drops one value. */
@Composable
private fun FilterRows(
    state: CsvExportUiState,
    onFilterChange: (TransactionFilter) -> Unit,
    onOpenDate: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenTags: () -> Unit,
    places: CsvExportPlaces,
) {
    val filter = state.filter
    val enabled = !state.isBusy

    @Composable
    fun chip(label: String, onRemove: () -> Unit, color: Color? = null) =
        RowChip(label, stringResource(R.string.csv_export_remove, label), onRemove, color)

    // Before the lists load, a row whose ids have no match yet reads "Loading…", never "All …".
    val loading = stringResource(R.string.csv_export_loading)
    val pending = !state.listsLoaded

    val period = dateLabel(filter)
    ChipsRow(
        icon = AppIcons.Calendar,
        title = stringResource(R.string.filter_period),
        emptyText = stringResource(R.string.csv_export_all_time),
        chips = listOfNotNull(period?.let { chip(it, { onFilterChange(filter.clearPeriod()) }) }),
        onClick = onOpenDate,
        modifier = places.period,
        enabled = enabled,
    )
    FinoraDivider(start = ListRowIconInset, end = ListRowInset)

    val noAccounts = filter.accountIds == TransactionFilter.NO_ACCOUNT
    ChipsRow(
        icon = AppIcons.Account,
        title = stringResource(R.string.filter_accounts),
        emptyText = if (pending && !noAccounts && filter.accountIds.isNotEmpty()) {
            loading
        } else {
            stringResource(if (noAccounts) R.string.filter_no_accounts_selected else R.string.filter_all_accounts_selected)
        },
        chips = if (noAccounts) {
            emptyList()
        } else {
            state.accounts.filter { it.id in filter.accountIds }.map { account ->
                chip(account.name, { onFilterChange(filter.removeAccount(account.id)) })
            }
        },
        onClick = onOpenAccounts,
        modifier = places.accounts,
        enabled = enabled,
    )
    FinoraDivider(start = ListRowIconInset, end = ListRowInset)

    val categoryChips = buildList {
        filter.categoryIds.forEach { id ->
            val category = state.categories.find { it.id == id } ?: return@forEach
            val directOnly = filter.categoryExact || id in filter.exactCategoryIds
            val label = if (directOnly) {
                stringResource(R.string.filter_category_direct_only, category.name)
            } else {
                category.name
            }
            add(chip(label, { onFilterChange(filter.removeCategory(id)) }))
        }
        if (filter.includeUncategorized) {
            add(chip(stringResource(R.string.picker_uncategorized), { onFilterChange(filter.removeUncategorized()) }))
        }
    }
    ChipsRow(
        icon = AppIcons.Category,
        title = stringResource(R.string.filter_categories),
        emptyText = if (pending && filter.categoryIds.isNotEmpty()) loading else stringResource(R.string.csv_export_all_categories),
        chips = categoryChips,
        onClick = onOpenCategories,
        enabled = enabled,
    )
    FinoraDivider(start = ListRowIconInset, end = ListRowInset)

    // Tinted the way TagChip tints a tag.
    val tagChips = state.tags.filter { it.id in filter.tagIds }.map { tag ->
        chip(tag.name, { onFilterChange(filter.removeTag(tag.id)) }, tag.color?.let { MaterialTheme.finance.accent(it) })
    }
    ChipsRow(
        icon = AppIcons.Tag,
        title = stringResource(R.string.filter_tags),
        emptyText = if (pending && filter.tagIds.isNotEmpty()) loading else stringResource(R.string.csv_export_any_tag),
        chips = tagChips,
        onClick = onOpenTags,
        supporting = if (filter.tagMode == TagMatchMode.ALL && filter.tagIds.isNotEmpty()) {
            stringResource(R.string.csv_export_tags_all)
        } else {
            null
        },
        enabled = enabled,
    )
}

/** The "In the file" summary in full: one labelled row per part of the one-line subtitle, none cut off. */
@Composable
private fun ExportDetailsSheet(summary: ExportSummary, zone: ZoneId, onDismiss: () -> Unit) {
    FinoraSheet(onDismiss = onDismiss) {
        SheetHeader(stringResource(R.string.csv_export_in_file))
        ExportDetailsCard(summary, zone)
    }
}

@Composable
private fun ExportDetailsCard(summary: ExportSummary, zone: ZoneId) {
    val locale = LocalLocale.current.platformLocale
    val rows = buildList {
        add(
            Triple(
                AppIcons.Receipt, stringResource(R.string.csv_export_details_count),
                pluralStringResource(R.plurals.csv_export_rows, summary.count, summary.count)
            )
        )
        summarySpan(summary, zone, locale)?.let {
            add(Triple(AppIcons.Calendar, stringResource(R.string.filter_period), it))
        }
        if (summary.currencies.isNotEmpty()) {
            add(
                Triple(
                    AppIcons.Currency, stringResource(R.string.csv_export_details_currencies),
                    summary.currencies.joinToString(", ")
                )
            )
        }
        add(
            Triple(
                AppIcons.Account, stringResource(R.string.csv_export_details_initial),
                stringResource(R.string.csv_export_details_initial_value)
            )
        )
    }
    GroupedCard(Modifier
        .fillMaxWidth()
        .padding(bottom = FinoraSpacing.lg)) {
        rows.forEachIndexed { index, (icon, label, value) ->
            if (index > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            DetailRow(
                icon,
                label,
                value,
                Modifier.padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.md),
            )
        }
    }
}

internal fun OperationType.exportLabelRes(): Int = when (this) {
    OperationType.INCOME -> R.string.filter_type_income
    OperationType.TRANSFER -> R.string.filter_type_transfers
    else -> R.string.filter_type_expenses
}

// ---- Previews ----

private val previewZone: ZoneId = ZoneId.of("Europe/Kyiv")

private fun previewMillis(year: Int, month: Int, day: Int): Long =
    LocalDate.of(year, month, day).atStartOfDay(previewZone).toInstant().toEpochMilli()

private fun previewAccount(id: Long, name: String, code: String, color: Long) =
    Account(id, name, CurrencyRegistry.get(code), AccountType.BANK, null, color, null, AccountStatus.ACTIVE, 0)

private val previewAccounts = listOf(
    previewAccount(1, "Monobank", "UAH", 0xFF00E599),
    previewAccount(2, "Cash", "USD", 0xFFFFA05A),
    previewAccount(3, "Revolut", "EUR", 0xFFC4A0FF),
)

private val previewCategories = listOf(
    Category(10, "Groceries", null, null, CategoryType.EXPENSE, null, 0),
    Category(11, "Fuel", null, null, CategoryType.EXPENSE, null, 0),
)

private val previewTags = listOf(
    Tag(20, "work", 0xFF5C8AF0, 0),
    Tag(21, "trip", null, 0),
)

private val previewSummary = ExportSummary(
    412,
    previewMillis(2026, 1, 3),
    previewMillis(2026, 11, 26),
    listOf("UAH", "USD"),
    listOf(
        previewLine(OperationType.EXPENSE, 3, "Groceries", -31_840, "UAH"),
        previewLine(OperationType.INCOME, 4, "Salary", 4_200_000, "UAH"),
        previewLine(OperationType.TRANSFER, 5, null, -125_000, "USD"),
    ),
)

private fun previewLine(type: OperationType, day: Int, category: String?, minor: Long, currency: String) =
    ExportLine(type, previewMillis(2026, 1, day), category, Money(minor, CurrencyRegistry.get(currency)))

private val previewFullFilter = TransactionFilter(
    types = setOf(OperationType.EXPENSE, OperationType.INCOME),
    accountIds = setOf(1L, 2L),
    categoryIds = setOf(10L, 11L),
    tagIds = setOf(20L),
    tagMode = TagMatchMode.ALL,
    from = previewMillis(2026, 1, 1),
    toExclusive = previewMillis(2027, 1, 1),
)

private fun previewState(
    filter: TransactionFilter = TransactionFilter(),
    summary: ExportSummary = previewSummary,
    isBusy: Boolean = false,
    exportResult: CsvExportResult? = null,
    errorMessage: String? = null,
) = CsvExportUiState(
    filter = filter,
    summary = summary,
    isCounted = true,
    isBusy = isBusy,
    exportResult = exportResult,
    errorMessage = errorMessage,
    accounts = previewAccounts,
    categories = previewCategories,
    tags = previewTags,
    listsLoaded = true,
)

/** No filter, full filter, 0 matches, busy, success, error. */
internal class CsvExportPreviewStates : PreviewParameterProvider<CsvExportUiState> {
    override val values = sequenceOf(
        previewState(),
        previewState(summary = previewLongSummary),
        previewState(filter = previewFullFilter),
        previewState(filter = previewFullFilter, summary = ExportSummary.EMPTY),
        previewState(filter = previewFullFilter, isBusy = true),
        previewState(filter = previewFullFilter, exportResult = CsvExportResult("finora-2026-11-27.csv", 412)),
        previewState(filter = previewFullFilter, errorMessage = "Disk full"),
    )
}

@Composable
private fun CsvPreviewBody(state: CsvExportUiState, dark: Boolean) {
    PreviewTheme(dark = dark) {
        CsvExportContent(
            state = state,
            zone = previewZone,
            fileName = "Finora-transactions-2026-12-31.csv",
            onBack = {},
            onFilterChange = {},
            onExport = {},
        )
    }
}

/** Long enough that the screen's one-line subtitle is cut. */
private val previewLongSummary = ExportSummary(
    1654,
    previewMillis(2023, 7, 31),
    previewMillis(2026, 11, 21),
    listOf("EUR", "PLN", "UAH", "USD"),
    listOf(
        ExportLine(OperationType.EXPENSE, previewMillis(2023, 7, 31), "Groceries and household", Money(-123_456_750, CurrencyRegistry.get("UAH"))),
        ExportLine(OperationType.EXPENSE, previewMillis(2023, 8, 1), null, Money(-1_250, CurrencyRegistry.get("PLN"))),
    ),
)

@Composable
private fun ExportDetailsPreviewBody(dark: Boolean) {
    PreviewTheme(dark = dark) {
        Column(Modifier.padding(FinoraSpacing.xl)) {
            SheetHeader(stringResource(R.string.csv_export_in_file))
            ExportDetailsCard(previewLongSummary, previewZone)
        }
    }
}

@Preview(name = "Export details sheet light", showBackground = true, widthDp = 360)
@Composable
internal fun ExportDetailsLightPreview() = ExportDetailsPreviewBody(dark = false)

@Preview(
    name = "Export details sheet dark",
    showBackground = true,
    backgroundColor = 0xFF0F1412,
    widthDp = 360
)
@Composable
private fun ExportDetailsDarkPreview() = ExportDetailsPreviewBody(dark = true)

@Preview(name = "CSV export light", showBackground = true, heightDp = 900)
@Composable
internal fun CsvExportLightPreview(@PreviewParameter(CsvExportPreviewStates::class) state: CsvExportUiState) =
    CsvPreviewBody(state, dark = false)

@Preview(name = "CSV export dark", showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 900)
@Composable
private fun CsvExportDarkPreview(@PreviewParameter(CsvExportPreviewStates::class) state: CsvExportUiState) =
    CsvPreviewBody(state, dark = true)

/** A whole year where the picture is taken: the label of a period reads its days there. Not this year, which has a name. */
private val previewYearFilter = ZoneId.systemDefault().let { here ->
    fun start(year: Int) = LocalDate.of(year, 1, 1).atStartOfDay(here).toInstant().toEpochMilli()
    previewFullFilter.copy(from = start(2024), toExclusive = start(2025))
}

/** Texts twice as large, on a phone of the usual width; what the conditions cannot show in one line. */
@Composable
private fun CsvExportLargeText(dark: Boolean) = CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
    val filter = previewYearFilter.copy(categoryIds = setOf(10L, 11L, 12L), tagIds = setOf(20L, 21L))
    CsvPreviewBody(previewState(filter).run { copy(categories = categories + Category(12, "Cafes", null, null, CategoryType.EXPENSE, null, 0)) }, dark)
}

@Preview(name = "CSV export, large text, light", showBackground = true, widthDp = 360, heightDp = 1600)
@Composable
private fun CsvExportLargeTextLightPreview() = CsvExportLargeText(dark = false)

@Preview(name = "CSV export, large text, dark", showBackground = true, backgroundColor = 0xFF0F1412, widthDp = 360, heightDp = 1600)
@Composable
private fun CsvExportLargeTextDarkPreview() = CsvExportLargeText(dark = true)

/** On a phone of the usual width: without conditions, with them, nothing found, before the count and the lists are there. */
internal class CsvExportWideStates : PreviewParameterProvider<CsvExportUiState> {
    override val values = sequenceOf(
        previewState(),
        previewState(previewYearFilter),
        previewState(
            previewYearFilter.copy(
                toExclusive = previewFullFilter.toExclusive,
                types = setOf(OperationType.EXPENSE),
                categoryIds = setOf(10L),
                includeUncategorized = true,
                tagIds = setOf(20L, 21L),
            ),
        ),
        previewState(previewYearFilter, ExportSummary.EMPTY),
        CsvExportUiState(filter = previewYearFilter),
    )
}

@Preview(name = "CSV export wide light", showBackground = true, widthDp = 360, heightDp = 780)
@Composable
private fun CsvExportWideLightPreview(@PreviewParameter(CsvExportWideStates::class) state: CsvExportUiState) = CsvPreviewBody(state, dark = false)

@Preview(name = "CSV export wide dark", showBackground = true, backgroundColor = 0xFF0F1412, widthDp = 360, heightDp = 780)
@Composable
private fun CsvExportWideDarkPreview(@PreviewParameter(CsvExportWideStates::class) state: CsvExportUiState) = CsvPreviewBody(state, dark = true)
