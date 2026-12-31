package com.yehor.finora.ui.data

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.R
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.ExportLine
import com.yehor.finora.domain.operation.ExportSummary
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.tag.Tag
import com.yehor.finora.domain.tag.TagMatchMode
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val FILE = "Finora-transactions-2026-12-31.csv"

/** The export as a file on a paper over its conditions. */
@RunWith(AndroidJUnit4::class)
class CsvExportPaperTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val lines = listOf(
        ExportLine(OperationType.EXPENSE, 0, null, Money(-31_840, CurrencyRegistry.get("UAH"))),
        ExportLine(OperationType.TRANSFER, 0, "Savings", Money(-125_000, CurrencyRegistry.get("USD"))),
    )
    private var state by mutableStateOf(
        CsvExportUiState(summary = ExportSummary(2, 0, 0, listOf("UAH", "USD"), lines), isCounted = true, listsLoaded = true),
    )

    private fun text(id: Int) = rule.activity.getString(id)

    private fun show() = rule.setContent {
        PreviewTheme(dark = true, style = StyleId.NOTHING) {
            CsvExportContent(state, ZoneOffset.UTC, FILE, onBack = {}, onFilterChange = { state = state.copy(filter = it) }, onExport = {})
        }
    }

    private fun type(id: Int) = rule.onNode(isToggleable() and hasText(text(id)))

    @Test
    fun severalTypesAreChosenAndTheLastOneStays() {
        show()
        val all = listOf(R.string.filter_type_expenses, R.string.filter_type_income, R.string.filter_type_transfers)
        all.forEach { type(it).assertIsOn().assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)) }
        type(R.string.filter_type_transfers).performScrollTo().performClick()
        type(R.string.filter_type_transfers).assertIsOff()
        type(R.string.filter_type_income).performScrollTo().performClick()
        assertEquals(setOf(OperationType.EXPENSE), state.filter.types)
        type(R.string.filter_type_expenses).performScrollTo().performClick()
        type(R.string.filter_type_expenses).assertIsOn()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text(R.string.csv_export_type_locked)))
        assertEquals(setOf(OperationType.EXPENSE), state.filter.types)
    }

    @Test
    fun resetIsThereOnlyWithConditions() {
        show()
        rule.onAllNodesWithText(text(R.string.filter_reset)).assertCountEquals(0)
        type(R.string.filter_type_income).performScrollTo().performClick()
        rule.onNodeWithText(text(R.string.filter_reset)).performClick()
        assertEquals(TransactionFilter(), state.filter)
        rule.onAllNodesWithText(text(R.string.filter_reset)).assertCountEquals(0)
    }

    @Test
    fun thePaperIsOnePhraseAndOpensTheDetails() {
        show()
        val count = rule.activity.resources.getQuantityString(R.plurals.csv_export_rows, 2, 2)
        rule.onNodeWithText(text(R.string.picker_uncategorized), useUnmergedTree = true).assertIsDisplayed()
        // A transfer has no category here, also when it was given one.
        rule.onAllNodesWithText(text(R.string.filter_type_transfers), useUnmergedTree = true).assertCountEquals(2)
        rule.onAllNodesWithText("Savings", useUnmergedTree = true).assertCountEquals(0)
        rule.onNodeWithContentDescription("$FILE, $count").performClick()
        rule.onNodeWithText(text(R.string.csv_export_details_currencies)).assertExists()
    }

    @Test
    fun nothingToExport() {
        state = state.copy(summary = ExportSummary.EMPTY)
        show()
        rule.onNodeWithContentDescription("$FILE, ${text(R.string.csv_export_count_zero)}").assertIsDisplayed()
        rule.onNodeWithText(text(R.string.csv_export_action)).assertIsNotEnabled()
        state = state.copy(summary = ExportSummary(2, 0, 0, listOf("UAH"), lines))
        rule.onNodeWithText(text(R.string.csv_export_action)).assertIsEnabled()
    }

    @Test
    fun conditionsWaitForTheirNamesAndSayWhenAllTagsAreNeeded() {
        state = state.copy(filter = TransactionFilter(tagIds = setOf(1, 2), tagMode = TagMatchMode.ALL), listsLoaded = false)
        show()
        fun tags() = rule.onNode(hasClickAction() and hasText(text(R.string.filter_tags)))
        tags().performScrollTo().assert(hasText(text(R.string.csv_export_loading), substring = true))
        state = state.copy(tags = listOf(Tag(1, "work", null, 0), Tag(2, "trip", null, 0)), listsLoaded = true)
        tags().assert(hasText("work, trip", substring = true)).assert(hasText(text(R.string.csv_export_tags_at_once), substring = true))
    }

    @Test
    fun nothingChangesWhileItExports() {
        state = state.copy(isBusy = true)
        show()
        type(R.string.filter_type_income).assertIsNotEnabled()
        rule.onNode(hasClickAction() and hasText(text(R.string.filter_period))).assertIsNotEnabled()
    }
}
