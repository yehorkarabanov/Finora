package com.yehor.finora.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.data.cloudbackup.CloudBackupStatus
import com.yehor.finora.data.update.UpdateStatus
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.update.AppVersion
import com.yehor.finora.ui.data.CloudBackupUiState
import com.yehor.finora.ui.data.CopyWidgetContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Settings where they are made of widgets. */
class SettingsWidgetsTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val done = mutableListOf<String>()

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)
    private fun button(id: Int) = rule.onNode(hasText(text(id)) and hasClickAction())

    private fun show(content: @Composable () -> Unit) = rule.setContent { PreviewTheme(dark = true, style = StyleId.NOTHING) { Column { content() } } }

    private fun showCopy(status: CloudBackupStatus, phoneHasLock: Boolean = true, enabled: Boolean = true) = show {
        CopyWidgetContent(
            CloudBackupUiState(status, phoneHasLock),
            onEnabledChange = { done += "switch $it" },
            onSetScreenLock = { done += "lock" },
            onSave = { done += "save" },
            onBringBack = { done += "restore" },
            enabled = enabled,
        )
    }

    /** A copy in a file has nothing to do with Google. */
    @Test
    fun aFileIsSavedAndBroughtBackWithoutGoogle() {
        showCopy(CloudBackupStatus(enabled = false, copiedAt = null, sizeBytes = 0))
        rule.onNodeWithText(text(R.string.cloud_backup_off)).assertExists()
        button(R.string.data_to_file).performClick()
        button(R.string.data_bring_back).performClick()
        rule.onNodeWithText(text(R.string.cloud_backup_title)).performClick()
        assertEquals(listOf("save", "restore", "switch true"), done)
    }

    @Test
    fun aFileInTheWorksIsWaitedFor() {
        showCopy(CloudBackupStatus(enabled = true, copiedAt = System.currentTimeMillis(), sizeBytes = 460_000), enabled = false)
        rule.onNodeWithText(text(R.string.transactions_day_today), substring = true).assertIsOn()
        button(R.string.data_to_file).assertIsNotEnabled()
        button(R.string.data_bring_back).assertIsNotEnabled()
    }

    @Test
    fun whatIsInTheWayIsSaid() {
        showCopy(CloudBackupStatus(enabled = true, copiedAt = null, sizeBytes = 0, tooLarge = true), phoneHasLock = false)
        rule.onNodeWithText(text(R.string.cloud_backup_not_made)).assertExists()
        rule.onNodeWithText(text(R.string.cloud_backup_too_large_help)).assertExists()
        button(R.string.cloud_backup_no_lock_set).performClick()
        button(R.string.data_to_file).assertIsEnabled()
        assertEquals(listOf("lock"), done)
    }

    private fun showVersion(latest: String) = show {
        VersionCard("2.4.0", UpdateStatus("2.4.0", AppVersion.parse(latest)), { done += "check" }, { done += it.substringAfterLast('/') }, { done += "daily $it" })
    }

    @Test
    fun theLatestVersionCanBeCheckedAgain() {
        showVersion("2.4.0")
        rule.onNodeWithText(text(R.string.settings_update_latest)).assertExists()
        rule.onNodeWithContentDescription(text(R.string.settings_version_check_action)).performClick()
        rule.onNodeWithText(text(R.string.settings_update_daily)).performClick()
        assertEquals(listOf("check", "daily false"), done)
    }

    @Test
    fun aNewVersionIsOpened() {
        showVersion("2.5.0")
        rule.onNodeWithText(text(R.string.settings_update_available, "2.5.0")).assertExists()
        rule.onNodeWithContentDescription(text(R.string.settings_version_check_action)).assertDoesNotExist()
        button(R.string.settings_update_open).performClick()
        assertEquals(1, done.size)
        assert("2.5.0" in done.single())
    }
}
