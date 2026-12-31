package com.yehor.finora.ui.events

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.display.EmptyArt
import com.yehor.finora.designsystem.component.display.EmptyState
import com.yehor.finora.designsystem.component.display.EventFigures
import com.yehor.finora.designsystem.component.display.FaceGrid
import com.yehor.finora.designsystem.component.display.LabeledAmounts
import com.yehor.finora.designsystem.component.display.PersonFace
import com.yehor.finora.designsystem.component.display.SheetTotal
import com.yehor.finora.designsystem.component.display.TotalPlace
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.event.EventParty
import com.yehor.finora.domain.event.EventSplitPlanner
import com.yehor.finora.domain.event.Owed
import com.yehor.finora.domain.event.owed
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.rate.RateTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The events where they are drawn in dots: what the drawings say has to stay in words. */
class EventLooksTest {

    @get:Rule
    val rule = createComposeRule()

    private fun show(fontScale: Float = 1f, content: @Composable () -> Unit) = rule.setContent {
        PreviewTheme(dark = true, style = StyleId.NOTHING) {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) { content() }
        }
    }

    private fun bounds(text: String) = rule.onNodeWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    @Test
    fun anEventSaysHowMuchIsSplit() {
        show { EventRow(previewEvent(), onOpen = {}) }
        rule.onNode(hasClickAction()).assert(hasText("2 not split"))
    }

    @Test
    fun aCardOfAnEventIsOneButtonThatSaysWhatWaits() {
        val opened = mutableListOf<Long>()
        show(fontScale = 2f) { EventCard(previewEvent(), onOpen = { opened += it }) }
        rule.onNode(hasClickAction()).assert(hasText("New Year")).assert(hasText("2 not split")).performClick()
        assertEquals(listOf(1L), opened)
    }

    @Test
    fun theRoundButtonSaysThatAnAiSplits() {
        var asked = 0
        val event = previewEvent()
        show { EventHero(event, EventDetailUiState(event), EventDetailActions(onSplitWithAi = { asked++ }), {}) }
        rule.onNodeWithContentDescription("Split with AI").performClick()
        assertEquals(1, asked)
    }

    /** What each gets back is under their face, and the debts between others open under a row. */
    @Test
    fun theResultHasAFaceForEverybodyWhoOwesMe() {
        val event = previewEvent()
        val plan = EventSplitPlanner(event.people, RateTable.EMPTY).plan(event.purchases)
        val opened = mutableListOf<Owed>()
        show { OwedResult(plan.owed, plan.reasons, { opened += it }) }
        rule.onNodeWithText("Vadym").assert(hasText("36 zł")).performClick()
        assertEquals(listOf("Vadym"), opened.map { it.person?.name })
        rule.onNodeWithContentDescription("Anna → Vadym").assertDoesNotExist()
        rule.onNodeWithText("Between others", substring = true).performClick()
        rule.onNodeWithContentDescription("Anna → Vadym").assertExists()
    }

    /** With a large text there are fewer faces in a row, and all of them are there. */
    @Test
    fun facesKeepTheirRoomWithALargeText() {
        show(fontScale = 2f) {
            Column(Modifier.width(280.dp)) { FaceGrid { previewPeople.forEach { PersonFace(it.avatar(), {}, value = "60 zł") } } }
        }
        val tops = previewPeople.map { bounds(it.name).top }
        assertTrue("$tops", tops.distinct().size > 1)
        assertTrue(bounds(previewPeople.first().name).width > 0f)
    }

    @Test
    fun theFormOpensThePeopleFromAnyFace() {
        var picked = 0
        val state = EventFormUiState(
            loading = false,
            input = EventFormInput("New Year", previewPeople.map { EventParty.idOf(it) }),
            candidates = eventCandidates(previewPeople, emptyList(), emptyList(), previewEvent().totals.first().currency),
        )
        show { EventFormContent(state, {}, {}, {}, { picked++ }, {}) }
        rule.onNodeWithText("Vadym").performClick()
        rule.onNodeWithText("More").performClick()
        assertEquals(2, picked)
    }

    @Test
    fun whoOwesWhomIsReadAsWords() {
        show { OwedLists(listOf(Owed(previewPeople.first(), null, previewEvent().totals.first()))) }
        rule.onNodeWithContentDescription("Vadym → me").assertExists()
        assertTrue(rule.onAllNodesWithText("→", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun aPersonLeftOutIsNotSelected() {
        val tapped = mutableListOf<String>()
        show {
            PartyPills(previewPeople.take(2).mapIndexed { i, it -> PartyPill(it.avatar(), takesPart = i == 0) { tapped += it.name } }, note = "60 each")
        }
        rule.onNodeWithText("Vadym").assertIsSelected()
        rule.onNodeWithText("Anna").assertIsNotSelected().performClick()
        assertEquals(listOf("Anna"), tapped)
    }

    /** Beside a drawing a name takes the lines it needs. */
    @Test
    fun longNamesWrapAtTwoTimes() {
        val long = "Aleksandra Konstantynopolitańska-Brzęczyszczykiewiczówna"
        val (from, to) = previewPeople.map { it.copy(name = long) }
        show(fontScale = 2f) {
            Column(Modifier.width(280.dp)) {
                Owed(from, to, previewEvent().totals.first()).OwesTitle(maxLines = 2)
                Text(long, Modifier.testTag("alone"))
            }
        }
        val alone = rule.onNodeWithTag("alone").fetchSemanticsNode().size.height
        val both = rule.onNodeWithContentDescription("$long → $long").fetchSemanticsNode().size.height
        assertTrue("$both for two names of $alone", both >= 2 * alone)
    }

    @Test
    fun theShareGoesUnderTheProgressWhereBothDoNotFit() {
        show(fontScale = 2f) {
            Column(Modifier.width(280.dp)) {
                EventFigures(LabeledAmounts("Spent together", listOf("366.00 $", "12.00 €")), LabeledAmounts("My share so far", listOf("78.00 $")), 1, 3, "1 of 3 split")
            }
        }
        val done = bounds("1 of 3 split")
        val share = bounds("My share so far 78.00 $")
        assertTrue("$done and $share", share.top >= done.bottom)
        rule.onNodeWithText("12.00 €").assertExists()
    }

    /** At the top as the figure of the sheet, or under the list: never twice. */
    @Test
    fun whatIsLeftStandsOnce() {
        val event = previewEvent(split = true)
        val line = event.owed().first { it.isMine }
        var style by mutableStateOf(StyleId.NOTHING)
        rule.setContent { PreviewTheme(dark = true, style = style) { OwedSheetContent(event, line, debt = line.amount, OwedActions()) } }
        StyleId.entries.forEach {
            rule.runOnIdle { style = it }
            assertEquals("$it", 1, rule.onAllNodesWithText("Left").fetchSemanticsNodes().size)
        }
    }

    /** Where the total went to the top, what follows the list does not move up to it. */
    @Test
    fun theButtonKeepsAwayFromTheList() {
        show {
            Column {
                Text("the list", Modifier.testTag("list"))
                SheetTotal("Left", "24.00 $", TotalPlace.Bottom)
                Text("the button", Modifier.testTag("button"))
            }
        }
        rule.onNodeWithText("Left").assertDoesNotExist()
        val (list, button) = listOf("list", "button").map { rule.onNodeWithTag(it).fetchSemanticsNode().boundsInRoot }
        assertTrue("$list and $button", button.top > list.bottom)
    }

    /** The words and the button come first, the drawing gets what is left. */
    @Test
    fun aLowScreenKeepsTheButton() {
        show {
            EmptyState(AppIcons.Event, "No events yet", "A party, a trip", Modifier.requiredSize(320.dp, 260.dp).testTag("page"), "New event", {}, EmptyArt.Salute)
        }
        val page = rule.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot
        val button = rule.onNodeWithText("New event").fetchSemanticsNode().boundsInRoot
        assertTrue("$button in $page", button.bottom <= page.bottom && button.top > bounds("A party").bottom)
        assertTrue(bounds("No events yet").top > page.top)
    }
}
