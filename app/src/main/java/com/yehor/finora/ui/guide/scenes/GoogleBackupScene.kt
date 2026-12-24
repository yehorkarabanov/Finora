package com.yehor.finora.ui.guide.scenes

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yehor.finora.BuildConfig
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.FinoraSnackbar
import com.yehor.finora.designsystem.component.guide.NoraMood
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.component.navigation.AddFabBottomOffsetDp
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.dataio.DataSummary
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.data.DataSection
import com.yehor.finora.ui.data.DataSummaryCard
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.navigation.Tab
import java.time.LocalDate
import java.time.ZoneId

private const val COPY = "copy"
private const val NO_LOCK = "noLock"

private const val STEP_BY_ITSELF = 0
private const val STEP_NEEDS_LOCK = 1
private const val STEP_NEW_PHONE = 2

/** What is in the drawn phone's Finora: the Data screen counts it, and the new phone gets it back. */
private const val ACCOUNTS = 3
private const val TRANSACTIONS = 128

/** The size of the last copy, in bytes. */
private const val COPY_BYTES = 46_000L

/** The copy was made at night, while the phone was charging. */
private const val COPY_HOUR = 3
private const val COPY_MINUTE = 12

/**
 * Android's own backup: it happens by itself, it needs a screen lock, and a new phone starts with everything in it.
 *
 * Belongs to pull request #123 (`feat/google-backup`). When it merges:
 * - replace every `guide_soon_*` label here with the app's own (the end of strings_guide.xml says which) and delete them;
 * - draw [CloudSection] with the app's `CloudBackupContent(CloudBackupUiState(CloudBackupStatus(...), phoneHasLock), ...)`;
 * - check that the section is still right under "Your data" on the Data screen, and that a restored phone still says so in
 *   a snackbar at the first start;
 * - `GuideFeatures.GOOGLE_BACKUP` also changes what the welcome and the backup chapter say: read both again.
 */
internal val GoogleBackupChapter = GuideChapter(
    topic = GuideTopic.GOOGLE_BACKUP,
    title = R.string.guide_google_title,
    summary = R.string.guide_google_summary,
    icon = AppIcons.Update,
    steps = listOf(
        GuideStep(R.string.guide_google_1_title, R.string.guide_google_1_text, beats = listOf(wait(1_800)), spot = COPY),
        GuideStep(R.string.guide_google_2_title, R.string.guide_google_2_text, spot = NO_LOCK, mood = NoraMood.ATTENTIVE),
        GuideStep(
            R.string.guide_google_3_title,
            R.string.guide_google_3_text,
            beats = listOf(wait(900), tap(APP_ICON_ANCHOR), wait(700)),
        ),
    ),
    action = GuideAction.DATA,
    picture = { GoogleBackupPicture() },
)

@Composable
private fun GuideScene.GoogleBackupPicture() {
    SubScreen(stringResource(R.string.data_title)) {
        DataSummaryCard(sampleSummary(), BuildConfig.VERSION_NAME)
        CloudSection(copied = step == STEP_BY_ITSELF && reached(STEP_BY_ITSELF, 1), phoneHasLock = step != STEP_NEEDS_LOCK)
    }
    TabBar(Tab.DASHBOARD)
    Over(step == STEP_NEW_PHONE) { PhoneHome(installed = reached(STEP_NEW_PHONE, 1)) }
    Over(during(STEP_NEW_PHONE, 2)) {
        HomeTab(sampleRecent())
        Box(Modifier.fillMaxSize().padding(bottom = AddFabBottomOffsetDp.dp), Alignment.BottomCenter) {
            Appear(during(STEP_NEW_PHONE, 3)) { FinoraSnackbar(restoredText(), actionLabel = null, onAction = {}) }
        }
    }
}

@Composable
private fun restoredText(): String = stringResource(
    R.string.guide_soon_cloud_backup_outcome_success,
    pluralStringResource(R.plurals.data_restore_outcome_accounts, ACCOUNTS, ACCOUNTS),
    pluralStringResource(R.plurals.data_restore_outcome_transactions, TRANSACTIONS, TRANSACTIONS),
)

private fun sampleSummary() = DataSummary(
    accounts = ACCOUNTS,
    activeAccounts = ACCOUNTS,
    categories = 58,
    tags = 6,
    transactions = TRANSACTIONS,
    transfers = 12,
    schedules = 3,
    firstOperationAt = startOf(LocalDate.now().minusMonths(4)),
    lastOperationAt = startOf(LocalDate.now()),
    databaseBytes = 220_000,
    schemaVersion = 8,
)

private fun startOf(day: LocalDate): Long = day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** The Google backup on the Data screen: its switch, the last copy, and what is in the way when the phone has no lock. */
@Composable
private fun GuideScene.CloudSection(copied: Boolean, phoneHasLock: Boolean) {
    DataSection(R.string.guide_soon_cloud_backup_title) {
        GroupedCard(Modifier.fillMaxWidth()) {
            SwitchRow(
                stringResource(R.string.guide_soon_cloud_backup_switch),
                checked = true,
                onCheckedChange = {},
                modifier = Modifier.anchor(COPY),
                subtitle = if (copied) lastCopy() else stringResource(R.string.guide_soon_cloud_backup_none_yet),
            )
            Appear(!phoneHasLock) {
                Column {
                    FinoraDivider(start = ListRowInset, end = ListRowInset)
                    NavigationRow(
                        AppIcons.Warning,
                        stringResource(R.string.guide_soon_cloud_backup_no_lock),
                        {},
                        Modifier.anchor(NO_LOCK),
                        subtitle = stringResource(R.string.guide_soon_cloud_backup_no_lock_action),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        Text(
            stringResource(R.string.guide_soon_cloud_backup_help),
            Modifier.padding(horizontal = FinoraSpacing.xs),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** "Last copy: 24 Dec, 03:12 · 46 kB". */
@Composable
private fun lastCopy(): String {
    val context = LocalContext.current
    val copiedAt = LocalDate.now().atTime(COPY_HOUR, COPY_MINUTE).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val at = DateUtils.formatDateTime(context, copiedAt, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH)
    return stringResource(R.string.guide_soon_cloud_backup_last, at, Formatter.formatShortFileSize(context, COPY_BYTES))
}
