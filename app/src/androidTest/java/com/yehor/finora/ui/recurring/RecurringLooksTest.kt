package com.yehor.finora.ui.recurring

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.analytics.UpcomingItem
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.recurring.GenerationIssue
import com.yehor.finora.domain.recurring.ScheduleDisplayState
import com.yehor.finora.domain.recurring.ScheduleStatus
import com.yehor.finora.domain.recurring.displayState
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The schedules where they are drawn as widgets: what the dots and circles say has to stay in words. */
class RecurringLooksTest {

    @get:Rule
    val rule = createComposeRule()

    private val today = LocalDate.of(2026, 11, 11)
    private val opened = mutableListOf<Long>()

    private fun show(fontScale: Float = 1f, content: @Composable () -> Unit) = rule.setContent {
        PreviewTheme(dark = true, style = StyleId.NOTHING) {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                Column(Modifier.verticalScroll(rememberScrollState())) { content() }
            }
        }
    }

    private fun row(status: ScheduleStatus = ScheduleStatus.ACTIVE, issue: GenerationIssue? = null) =
        previewSchedule(7, status = status).let { RecurringRow(it, it.displayState(), issue) }

    @Test
    fun theNextDaysSayBothSums() {
        val salary = previewSchedule(2, "Salary", TransactionKind.INCOME)
        show { NextThirtyDaysCard(listOf(UpcomingItem(previewSchedule(), today.plusDays(2)), UpcomingItem(salary, today.plusDays(3))), today) }
        rule.onNode(hasText("Out")).assert(hasText("1\u00A0250 $"))
        rule.onNode(hasText("In")).assert(hasText("1\u00A0250 $"))
    }

    @Test
    fun aRowSaysWhenItIsDueAndOpens() {
        show { RecurringListRow(row(), today, { opened += it }) }
        rule.onNode(hasClickAction()).assert(hasText("in 20 days")).performClick()
        assertEquals(listOf(7L), opened)
    }

    @Test
    fun aRowSaysWhatIsWrongWithIt() {
        show(fontScale = 2f) { RecurringListRow(row(issue = GenerationIssue.ACCOUNT_ARCHIVED), today, {}) }
        rule.onNode(hasClickAction()).assert(hasText("Account archived. Nothing is created."))
    }

    @Test
    fun aPausedOneHasAButtonToGoOn() {
        show { RecurringListRow(row(ScheduleStatus.PAUSED), today, { opened += it }) }
        rule.onNodeWithText("Every month").assertExists()
        rule.onNodeWithContentDescription("Resume").performClick()
        assertEquals(ScheduleDisplayState.PAUSED, row(ScheduleStatus.PAUSED).state)
        assertEquals(listOf(7L), opened)
    }

    @Test
    fun theCirclesReadTheDatesToCome() {
        show(fontScale = 2f) { RecurringHero(previewSchedule(), upcoming = listOf(LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1)), today = today) }
        rule.onNodeWithContentDescription("Upcoming, 1 Dec, 1 Jan").assertExists()
    }

    @Test
    fun theButtonsPauseSkipAndResume() {
        val done = mutableListOf<String>()
        show {
            ScheduleActions(false, { done += "pause" }, {}, { done += "skip" })
            ScheduleActions(true, {}, { done += "resume" }, {})
        }
        listOf("Pause", "Skip", "Resume").forEach { rule.onNodeWithText(it).performClick() }
        assertEquals(listOf("pause", "skip", "resume"), done)
    }

    @Test
    fun anEntryOfTheHistoryOpens() {
        val money = previewSchedule().money
        show(fontScale = 2f) {
            ScheduleHistory(HistoryView(listOf(HistoryRow.Generated(today, 5, money), HistoryRow.Skipped(today.minusMonths(1))), hasMore = false)) { opened += it }
        }
        rule.onNodeWithText("Skipped").assertExists()
        rule.onNode(hasClickAction()).performScrollTo().performClick()
        assertEquals(listOf(5L), opened)
    }
}
