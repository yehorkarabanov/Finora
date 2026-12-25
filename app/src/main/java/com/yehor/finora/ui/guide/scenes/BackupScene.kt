package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yehor.finora.BuildConfig
import com.yehor.finora.R
import com.yehor.finora.data.dataio.CsvExportResult
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.designsystem.component.guide.NoraMood
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.category.DefaultCategories
import com.yehor.finora.domain.dataio.BackupFileNames
import com.yehor.finora.domain.dataio.CsvFormat
import com.yehor.finora.domain.dataio.DataSummary
import com.yehor.finora.domain.guide.GuideFeatures
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.operation.ExportSummary
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.ui.data.CsvExportContent
import com.yehor.finora.ui.data.CsvExportUiState
import com.yehor.finora.ui.data.DataSummaryCard
import com.yehor.finora.ui.data.RestorePreviewBody
import com.yehor.finora.ui.guide.stage.Beat
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.navigation.LocalShellBottomPadding
import com.yehor.finora.ui.navigation.ShellContentBottomPaddingDp
import com.yehor.finora.ui.navigation.Tab
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

private const val SUMMARY = "data:summary"
private const val FIGURES = "data:figures"
private const val BACK_UP = "data:backup"
private const val RESTORE = "data:restore"
private const val CSV = "data:csv"
private const val CLOUD = "place:cloud"
private const val REPLACE = "restore:replace"
private const val CSV_SCREEN = "csv"
private const val CSV_EXPORT = "csv:export"

/** Steps of the chapter, by what they are about. */
private const val STEP_BACK_UP = 1
private const val STEP_RESTORE = 2
private const val STEP_CSV = 3

/** The Accounts and the Period row of the CSV export, as a part of the screen's height: the screen is drawn whole. */
private const val CSV_ACCOUNTS_Y = 0.385f
private const val CSV_PERIOD_Y = 0.375f

/** A copy that isn't on this phone, the way back from it, and the spreadsheet. */
internal val BackupChapter = GuideChapter(
    topic = GuideTopic.BACKUP,
    title = R.string.guide_backup_title,
    summary = R.string.guide_backup_summary,
    icon = AppIcons.Data,
    steps = listOf(
        GuideStep(
            R.string.guide_backup_1_title,
            if (GuideFeatures.GOOGLE_BACKUP) R.string.guide_backup_1_text_google else R.string.guide_backup_1_text,
            spot = SUMMARY,
            mood = NoraMood.ATTENTIVE,
        ),
        GuideStep(
            R.string.guide_backup_2_title,
            R.string.guide_backup_2_text,
            labels = listOf(R.string.data_backup_button),
            beats = listOf(tap(BACK_UP), wait(1_300), tap(CLOUD), wait(700)),
        ),
        GuideStep(
            R.string.guide_backup_3_title,
            R.string.guide_backup_3_text,
            labels = listOf(R.string.data_restore_button),
            beats = listOf(tap(RESTORE), wait(2_600), tap(REPLACE)),
        ),
        GuideStep(
            R.string.guide_backup_4_title,
            R.string.guide_backup_4_text,
            beats = listOf(
                tap(CSV),
                Beat.Tap(CSV_SCREEN, y = CSV_ACCOUNTS_Y),
                Beat.Tap(CSV_SCREEN, y = CSV_PERIOD_Y),
                wait(700),
                tap(CSV_EXPORT),
            ),
        ),
    ),
    action = GuideAction.DATA,
    picture = { BackupPicture() },
)

@Composable
private fun GuideScene.BackupPicture() {
    val today = remember { LocalDate.now() }
    val zone = remember { ZoneId.systemDefault() }
    // Named at the minute the drawn phone shows.
    val now = remember(today) { LocalDateTime.of(today, LocalTime.of(9, 41)).atZone(zone).toInstant().toEpochMilli() }
    val file = remember(now) { BackupFileNames.backup(now, zone) }
    val mine = remember(today) { myRecords(today, zone) }
    // The third step is on the new phone: nothing there until the file is in.
    val shown = if (step == STEP_RESTORE && !reached(STEP_RESTORE, 3)) emptyApp() else mine
    DataPage(shown, saved = file.takeIf { step == STEP_BACK_UP && reached(STEP_BACK_UP, 4) })
    SceneSheet(open = during(STEP_BACK_UP, 1) && !reached(STEP_BACK_UP, 4)) { SaveTo(file) }
    SceneDialog(
        open = during(STEP_RESTORE, 1) && !reached(STEP_RESTORE, 3),
        over = {
            // The body's own buttons cannot be marked: this stands where "Replace" is, above "Cancel".
            Spacer(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = FinoraSpacing.xxl)
                    .padding(bottom = FinoraSpacing.xxl + FinoraSize.touch + FinoraSpacing.xs)
                    .fillMaxWidth()
                    .height(FinoraSize.button)
                    .anchor(REPLACE),
            )
        },
    ) {
        RestorePreviewBody(emptyApp(), mine, upgradedFrom = null, backedUpFirst = false, {}, {}, {})
    }
    Over(reached(STEP_CSV, 1)) { CsvExport(today, zone, now) }
    SceneSheet(open = reached(STEP_CSV, 5)) { Spreadsheet(BackupFileNames.csv(now, zone), today) }
}

// ---- The Data screen ----

/** Two years of records. */
private fun myRecords(today: LocalDate, zone: ZoneId) = DataSummary(
    accounts = 5,
    activeAccounts = 5,
    categories = defaultCategories + 3,
    tags = 6,
    transactions = 1_284,
    transfers = 96,
    schedules = 3,
    firstOperationAt = today.minusYears(2).atStartOfDay(zone).toInstant().toEpochMilli(),
    lastOperationAt = today.atStartOfDay(zone).toInstant().toEpochMilli(),
    databaseBytes = 612_000,
    schemaVersion = FinoraDatabase.VERSION,
)

/** Finora right after it was installed: its own categories and nothing else. */
private fun emptyApp() = DataSummary(
    accounts = 0,
    activeAccounts = 0,
    categories = defaultCategories,
    tags = 0,
    transactions = 0,
    transfers = 0,
    schedules = 0,
    firstOperationAt = null,
    lastOperationAt = null,
    databaseBytes = 118_000,
    schemaVersion = FinoraDatabase.VERSION,
)

private val defaultCategories: Int = DefaultCategories.all.sumOf { (_, root) -> 1 + root.children.size }

@Composable
private fun GuideScene.DataPage(summary: DataSummary, saved: String?) {
    MoreScreen(stringResource(R.string.data_title)) {
        val to = when {
            step == STEP_CSV || saved != null -> BACK_UP
            // Just far enough for the row below to be clear of the tab bar.
            step == STEP_RESTORE -> FIGURES
            else -> null
        }
        ScenePage(to, below = FinoraSpacing.lg) {
            Box(Modifier.anchor(SUMMARY)) {
                DataSummaryCard(summary, BuildConfig.VERSION_NAME)
                Spacer(Modifier.padding(top = FiguresTop).fillMaxWidth().anchor(FIGURES))
            }
            SampleSection(stringResource(R.string.data_backup_title)) {
                GroupedCard(Modifier.fillMaxWidth()) {
                    NavigationRow(AppIcons.Data, stringResource(R.string.data_backup_button), {}, Modifier.anchor(BACK_UP))
                    Appear(saved != null) {
                        Column {
                            FinoraDivider(start = ListRowInset, end = ListRowInset)
                            SavedNote(saved.orEmpty(), Modifier.padding(horizontal = ListRowInset, vertical = FinoraSpacing.md))
                        }
                    }
                }
            }
            SampleSection(stringResource(R.string.data_restore_title)) {
                GroupedCard(Modifier.fillMaxWidth()) {
                    NavigationRow(AppIcons.Archive, stringResource(R.string.data_restore_button), {}, Modifier.anchor(RESTORE))
                }
            }
            SampleSection(stringResource(R.string.data_export_csv_title)) {
                GroupedCard(Modifier.fillMaxWidth()) {
                    NavigationRow(AppIcons.Export, stringResource(R.string.data_export_csv_button), {}, Modifier.anchor(CSV))
                }
            }
            SampleSection(stringResource(R.string.data_wipe_title)) {
                GroupedCard(Modifier.fillMaxWidth()) {
                    NavigationRow(
                        AppIcons.Delete,
                        stringResource(R.string.data_wipe_button),
                        {},
                        subtitle = stringResource(R.string.data_wipe_subtitle),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

/** Where the summary's card starts below its title. */
private val FiguresTop = 40.dp

/** What the Data screen says once the file is written. */
@Composable
private fun SavedNote(file: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
            Icon(AppIcons.Success, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.data_backup_done_title) + " ($file)", style = MaterialTheme.typography.titleSmall)
        }
        Text(
            stringResource(R.string.data_backup_notice),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Where the file goes. On a phone this is the system's own window, here only the choice in it. */
@Composable
private fun GuideScene.SaveTo(file: String) {
    val chosen = reached(STEP_BACK_UP, 3)
    Text(file, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    GroupedCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Place("internet", R.string.guide_sample_cloud, Modifier.anchor(CLOUD), chosen)
        Place("freelance", R.string.guide_sample_computer)
        Place("phone", R.string.guide_sample_this_phone)
    }
}

@Composable
private fun Place(icon: String, name: Int, modifier: Modifier = Modifier, chosen: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    ListRow(
        icon = { RoundIcon(IconCatalog.get(icon), if (chosen) scheme.primary else scheme.onSurfaceVariant) },
        title = stringResource(name),
        subtitle = null,
        trailing = { if (chosen) Icon(AppIcons.Success, contentDescription = null, tint = scheme.primary) },
        modifier = modifier,
    )
}

// ---- CSV ----

/** The export screen: first everything, then one account, then one month of it. */
@Composable
private fun GuideScene.CsvExport(today: LocalDate, zone: ZoneId, now: Long) {
    val accounts = sampleAccounts()
    val month = today.minusMonths(1).withDayOfMonth(1)
    val oneAccount = reached(STEP_CSV, 2)
    val oneMonth = reached(STEP_CSV, 3)
    fun at(date: LocalDate) = date.atStartOfDay(zone).toInstant().toEpochMilli()
    val summary = when {
        oneMonth -> ExportSummary(38, at(month), at(month.plusDays(27)), listOf("EUR"))
        oneAccount -> ExportSummary(904, at(today.minusYears(2)), now, listOf("EUR"))
        else -> ExportSummary(1_380, at(today.minusYears(2)), now, listOf("EUR", "USD"))
    }
    Box(Modifier.fillMaxSize().anchor(CSV_SCREEN)) {
        // The tab bar stays under this screen, and the export button above it.
        CompositionLocalProvider(LocalShellBottomPadding provides ShellContentBottomPaddingDp.dp) {
            CsvExportContent(
                CsvExportUiState(
                    filter = TransactionFilter(
                        accountIds = if (oneAccount) setOf(accounts.card.id) else emptySet(),
                        from = at(month).takeIf { oneMonth },
                        toExclusive = at(month.plusMonths(1)).takeIf { oneMonth },
                    ),
                    summary = summary,
                    exportResult = CsvExportResult(BackupFileNames.csv(now, zone), summary.count).takeIf { reached(STEP_CSV, 5) },
                    accounts = listOf(accounts.card, accounts.cash, accounts.savings, accounts.dollars),
                    listsLoaded = true,
                ),
                zone,
                onBack = {},
                onFilterChange = {},
                onExport = {},
            )
        }
        TabBar(Tab.DASHBOARD)
        // The export button at the bottom of that screen.
        Spacer(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = FinoraSpacing.xl)
                .padding(bottom = ShellContentBottomPaddingDp.dp + FinoraSpacing.md)
                .fillMaxWidth()
                .height(FinoraSize.button)
                .anchor(CSV_EXPORT),
        )
    }
}

/** The columns of the file worth showing, by their names in it. */
private val SheetColumns = listOf("date", "account", "amount", "category").onEach { check(it in CsvFormat.HEADER) }

/** The file as a table: the names of its columns, then the entries. */
@Composable
private fun Spreadsheet(file: String, today: LocalDate) {
    val month = today.minusMonths(1)
    val card = stringResource(R.string.guide_sample_card)
    fun day(number: Int) = month.withDayOfMonth(number).toString()
    val rows = listOf(
        listOf(day(27), card, "-48.20", sampleCategory("groceries").name),
        listOf(day(25), card, "-12.00", sampleCategory("entertainment").name),
        listOf(day(23), card, "-45.00", sampleCategory("clothing").name),
        listOf(day(22), card, "-7.90", sampleCategory("pharmacy").name),
        listOf(day(20), card, "1920.00", sampleCategory("salary").name),
        listOf(day(19), card, "-14.00", sampleCategory("taxi").name),
    )
    Text(file, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    GroupedCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        SheetRow(SheetColumns, header = true)
        rows.forEach {
            FinoraDivider()
            SheetRow(it)
        }
    }
}

/** How the width is shared between [SheetColumns]. */
private val ColumnWeights = listOf(1.2f, 0.85f, 0.9f, 1.2f)

@Composable
private fun SheetRow(cells: List<String>, header: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (header) scheme.surfaceContainerHighest else scheme.surfaceContainerLow)
            .padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.lg),
    ) {
        cells.forEachIndexed { index, cell ->
            Text(
                cell,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (header) FontWeight.SemiBold else null,
                color = if (header) scheme.onSurfaceVariant else scheme.onSurface,
                textAlign = if (SheetColumns[index] == "amount") TextAlign.End else TextAlign.Start,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(ColumnWeights[index]),
            )
        }
    }
}
