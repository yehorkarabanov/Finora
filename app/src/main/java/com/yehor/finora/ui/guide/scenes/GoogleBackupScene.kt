package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.data.cloudbackup.CloudBackupStatus
import com.yehor.finora.designsystem.component.display.FinoraSnackbar
import com.yehor.finora.designsystem.component.guide.NoraMood
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.dataio.DataSummary
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.data.CloudBackupContent
import com.yehor.finora.ui.data.CloudBackupUiState
import com.yehor.finora.ui.data.DataTop
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.navigation.shellSnackbarBottom
import java.time.LocalDate
import java.time.LocalTime

private const val COPY = "copy"
private const val NO_LOCK = "noLock"

private const val STEP_BY_ITSELF = 0
private const val STEP_NEEDS_LOCK = 1
private const val STEP_NEW_PHONE = 2

/** The size of the last copy, in bytes. */
private const val COPY_BYTES = 46_000L

/** The copy was made at night, while the phone was charging. */
private val CopyTime: LocalTime = LocalTime.of(3, 12)

/** Android's own backup: it happens by itself, it needs a screen lock, and a new phone starts with everything in it. */
internal val GoogleBackupChapter = GuideChapter(
    topic = GuideTopic.GOOGLE_BACKUP,
    title = R.string.guide_google_title,
    summary = R.string.guide_google_summary,
    icon = { AppIcons.Update },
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
    val records = remember { sampleRecords(LocalDate.now()) }
    MoreScreen(stringResource(R.string.data_title)) {
        val data = remember(records) { sampleData(records, LocalDate.now()) }
        DataTop(data, { asTile -> CloudSection(step == STEP_BY_ITSELF && reached(STEP_BY_ITSELF, 1), step != STEP_NEEDS_LOCK, asTile) })
    }
    Over(step == STEP_NEW_PHONE) { PhoneHome(installed = reached(STEP_NEW_PHONE, 1)) }
    Over(during(STEP_NEW_PHONE, 2)) {
        HomeTab(sampleRecent())
        Box(Modifier.fillMaxSize().padding(bottom = shellSnackbarBottom(fabBound = false)), Alignment.BottomCenter) {
            Appear(during(STEP_NEW_PHONE, 3)) { FinoraSnackbar(restoredText(records), actionLabel = null, onAction = {}) }
        }
    }
}

@Composable
private fun restoredText(records: DataSummary): String = stringResource(
    R.string.cloud_backup_outcome_success,
    pluralStringResource(R.plurals.data_restore_outcome_accounts, records.accounts, records.accounts),
    pluralStringResource(R.plurals.data_restore_outcome_transactions, records.transactions, records.transactions),
)

/** The Google backup on the Data screen. [copied] is after the first night on the charger. */
@Composable
private fun GuideScene.CloudSection(copied: Boolean, phoneHasLock: Boolean, asTile: Boolean) {
    Box {
        CloudBackupContent(sampleCloudBackup(copied, phoneHasLock), asTile, onEnabledChange = {}, onSetScreenLock = {})
        Column(Modifier.padding(top = if (asTile) 0.dp else SectionTitleHeight).fillMaxWidth()) {
            StandIn(COPY, Modifier.fillMaxWidth().height(if (asTile) SwitchTileHeight else SwitchRowHeight))
            StandIn(NO_LOCK, Modifier.fillMaxWidth().height(WarningRowHeight))
        }
    }
}

/** What stands above the rows of [CloudSection]. */
private val SectionTitleHeight = 32.dp

/** Its switch with the line about the last copy. */
private val SwitchRowHeight = 61.dp

/** The same as a tile: the icon over the two lines. */
private val SwitchTileHeight = 130.dp

/** The warning that there is no lock: two lines and what a tap does. */
private val WarningRowHeight = 82.dp

/** The state of the Google backup on a phone that has made its copy last night, or none yet. */
internal fun sampleCloudBackup(copied: Boolean, phoneHasLock: Boolean = true): CloudBackupUiState {
    val copiedAt = LocalDate.now().millis(CopyTime)
    return CloudBackupUiState(
        CloudBackupStatus(enabled = true, copiedAt = copiedAt.takeIf { copied }, sizeBytes = if (copied) COPY_BYTES else 0),
        phoneHasLock,
    )
}
