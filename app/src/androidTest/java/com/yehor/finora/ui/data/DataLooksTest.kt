package com.yehor.finora.ui.data

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isNotEnabled
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.R
import com.yehor.finora.data.cloudbackup.CloudBackupStatus
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.dataio.DataSummary
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.ui.common.compactRangeLabel
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The Data screen has two layouts; whatever one can do, the other can. */
@RunWith(AndroidJUnit4::class)
class DataLooksTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var style by mutableStateOf(StyleId.FINORA)
    private var fontScale by mutableFloatStateOf(1f)
    private var cloud by mutableStateOf(CloudBackupUiState(CloudBackupStatus(enabled = true, copiedAt = null, sizeBytes = 0)))
    private var state by mutableStateOf(
        DataUiState(
            summary = DataSummary(
                accounts = 9, activeAccounts = 8, transactions = 1284, transfers = 146, categories = 31, tags = 8, schedules = 3,
                firstOperationAt = null, lastOperationAt = null, databaseBytes = 2_400_000, schemaVersion = 9,
            ),
            months = listOf(3, 41, 12).mapIndexed { index, operations -> MonthCount(YearMonth.of(2026, 10 + index), operations) },
        ),
    )
    private val calls = mutableListOf<String>()

    private fun text(id: Int, vararg args: Any) = rule.activity.getString(id, *args)

    private fun show() = rule.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            PreviewTheme(dark = true, style = style) {
                DataContent(
                    state, SnackbarHostState(), { calls += "back" }, { calls += "backup" }, { calls += "restore" }, { calls += "csv" }, { calls += "wipe" },
                    cloudBackupSection = { CloudBackupContent(cloud, it, { calls += "cloud $it" }, { calls += "lock" }) },
                )
            }
        }
    }

    private fun inBoth(check: () -> Unit) = StyleId.entries.forEach {
        rule.runOnIdle { style = it }
        rule.waitForIdle()
        check()
    }

    private fun action(name: String): SemanticsNodeInteraction = rule.onNode(hasClickAction() and says(name))

    private fun says(name: String) = hasText(name) or hasAnyDescendant(hasText(name))

    private val actions get() = listOf(
        // A tile has no title over it, so it says itself what the file is for.
        "backup" to text(R.string.data_backup_button),
        "restore" to text(if (style == StyleId.FINORA) R.string.data_restore_button else R.string.data_restore_title),
        "csv" to text(R.string.data_export_csv_button),
        "wipe" to text(R.string.data_wipe_button),
    )

    @Test
    fun everyActionIsThereAndIsDoneOnce() {
        show()
        inBoth {
            calls.clear()
            actions.forEach { (_, name) -> action(name).performScrollTo().performClick() }
            rule.onNode(isToggleable()).performScrollTo().performClick()
            assertEquals("$style", actions.map { it.first } + "cloud false", calls)
        }
    }

    @Test
    fun nothingCanBeStartedWhileBusy() {
        state = state.copy(isBusy = true, exportState = ExportState.Exporting)
        show()
        inBoth {
            // A row that is off has no click any more, a tile keeps it and is off.
            actions.forEach { (_, name) -> rule.onNode(says(name) and isNotEnabled()).assertExists() }
            rule.onNode(hasText(text(R.string.data_backup_exporting))).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun aFailedCopyIsExplained() {
        state = state.copy(exportState = ExportState.Failed("disk full"))
        show()
        inBoth { rule.onNode(hasText(text(R.string.data_backup_failed, "disk full"))).performScrollTo().assertIsDisplayed() }
    }

    @Test
    fun aPhoneWithoutALockIsWarned() {
        cloud = cloud.copy(phoneHasLock = false)
        show()
        inBoth {
            calls.clear()
            action(text(R.string.cloud_backup_no_lock)).performScrollTo().performClick()
            assertEquals("$style", listOf("lock"), calls)
        }
    }

    @Test
    fun everythingIsReachedWithLargeText() {
        fontScale = 2f
        show()
        inBoth { actions.forEach { (_, name) -> action(name).performScrollTo().assertIsDisplayed() } }
    }

    @Test
    fun theMonthsAreReadAsAWhole() {
        style = StyleId.NOTHING
        show()
        val whole = rule.activity.resources.getQuantityString(R.plurals.data_months_a11y, 41, 3, 41, 12)
        rule.onNode(hasContentDescription(whole)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun withoutOperationsThereAreNoMonths() {
        style = StyleId.NOTHING
        state = state.copy(summary = state.summary!!.copy(transactions = 0, transfers = 0), months = emptyList())
        show()
        rule.onAllNodes(hasContentDescription("0") or hasText("0")).onFirst().assertExists()
        rule.onNode(hasContentDescription(rule.activity.resources.getQuantityString(R.plurals.data_months_a11y, 0, 0, 0, 0))).assertDoesNotExist()
    }

    private fun openDetails() = action(text(R.string.data_details)).performScrollTo().performClick()

    private fun days(count: Int) = text(R.string.data_details_recorded) + ": " + rule.activity.resources.getQuantityString(R.plurals.date_range_days, count, count)

    @Test
    fun theDetailsAreReadWithTheirWholeNamesAlsoWhileBusy() {
        style = StyleId.NOTHING
        state = state.copy(summary = sampleDetails(LocalDate.of(2025, 9, 4), LocalDate.of(2026, 6, 9)), appVersion = "1.0", isBusy = true)
        show()
        openDetails()
        val range = compactRangeLabel(LocalDate.of(2025, 9, 4), LocalDate.of(2026, 6, 9))
        listOf(days(279), range, text(R.string.data_schedules) + ": 3", text(R.string.data_schema_version) + ": 7", text(R.string.data_app_version) + ": 1.0")
            .forEach { rule.onNode(hasContentDescription(it)).performScrollTo().assertIsDisplayed() }
        rule.onNode(hasContentDescription(text(R.string.data_database_size), substring = true)).assertExists()
    }

    @Test
    fun oneDayHasOneDateAndNoOperationsHaveNone() {
        style = StyleId.NOTHING
        val day = LocalDate.of(2025, 9, 4)
        state = state.copy(summary = sampleDetails(day, day))
        show()
        openDetails()
        rule.onNode(hasContentDescription(days(1))).assertExists()
        rule.onNode(hasContentDescription(compactRangeLabel(day, day))).assertExists()
        rule.runOnIdle { state = state.copy(summary = sampleDetails(null, null)) }
        rule.onNode(hasText(text(R.string.data_period_empty))).performScrollTo().assertIsDisplayed()
        rule.onNode(hasContentDescription(text(R.string.data_details_recorded), substring = true)).assertDoesNotExist()
        rule.onNode(hasContentDescription(text(R.string.data_schema_version) + ": 7")).assertExists()
    }

    @Test
    fun theDetailsAreReachedWithLargeText() {
        style = StyleId.NOTHING
        fontScale = 2f
        state = state.copy(summary = sampleDetails(LocalDate.of(1996, 12, 24), LocalDate.of(2026, 6, 9)), appVersion = "1.0")
        show()
        openDetails()
        rule.onNode(hasContentDescription(text(R.string.data_app_version) + ": 1.0")).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theSizeIsNotNamedBeforeItIsKnown() {
        style = StyleId.NOTHING
        state = DataUiState()
        show()
        rule.onNode(says(text(R.string.data_details_hint)) and hasClickAction()).performScrollTo().assertIsDisplayed()
    }
}
