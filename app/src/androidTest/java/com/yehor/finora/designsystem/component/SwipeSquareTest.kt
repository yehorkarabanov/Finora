package com.yehor.finora.designsystem.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.widget.FigureTile
import com.yehor.finora.designsystem.component.widget.SwipeSquare
import com.yehor.finora.designsystem.component.widget.WidgetPage
import com.yehor.finora.designsystem.component.widget.WidgetRow
import com.yehor.finora.designsystem.component.widget.rememberSquareState
import com.yehor.finora.designsystem.gesture.horizontalSwipe
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.model.StyleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** A square turns its pages by a tap, a swipe and TalkBack, and gives the swipe away at its ends. */
class SwipeSquareTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var pages by mutableIntStateOf(3)
    private var previous = 0
    private var next = 0
    private var onClick: (() -> Unit)? = null

    @Test
    fun aTapTurnsThePageAndTheLastReturns() {
        rule.setContent { Host() }
        for (page in listOf(0, 1, 2, 0)) {
            assertPage(page)
            square().performClick()
        }
    }

    @Test
    fun withSomethingToOpenOnlyASwipeTurnsThePage() {
        var opened = 0
        onClick = { opened++ }
        rule.setContent { Host() }
        square().performClick()
        assertPage(0)
        assertEquals(1, opened)
        square().performTouchInput { swipeLeft() }
        assertPage(1)
        assertEquals(1, opened)
        act(R.string.widget_next_page)
        assertPage(2)
    }

    @Test
    fun aSwipeTurnsThePageBothWays() {
        rule.setContent { Host() }
        square().performTouchInput { swipeLeft() }
        assertPage(1)
        square().performTouchInput { swipeRight() }
        assertPage(0)
        // The page a swipe left is the one a tap goes on from.
        square().performTouchInput { swipeLeft() }
        square().performClick()
        assertPage(2)
        assertEquals(0 to 0, previous to next)
    }

    @Test
    fun aSwipePastTheEndIsLeftToTheParent() {
        rule.setContent { Host() }
        repeat(2) { square().performTouchInput { swipeLeft() } }
        assertPage(2)
        assertEquals("before the end", 0, next)
        square().performTouchInput { swipeLeft() }
        assertPage(2)
        assertEquals(1, next)
        assertEquals(0, previous)
    }

    @Test
    fun aSwipeBeforeTheFirstPageIsLeftToTheParent() {
        rule.setContent { Host() }
        square().performTouchInput { swipeRight() }
        assertPage(0)
        assertEquals(1 to 0, previous to next)
    }

    @Test
    fun aSinglePageLeavesEverySwipeToTheParent() {
        pages = 1
        rule.setContent { Host() }
        square().performTouchInput { swipeLeft() }
        assertPage(0)
        assertEquals(1, next)
    }

    @Test
    fun talkBackHasNextAndPrevious() {
        rule.setContent { Host() }
        assertEquals(listOf(R.string.widget_next_page), actions())
        act(R.string.widget_next_page)
        assertPage(1)
        assertEquals(listOf(R.string.widget_next_page, R.string.widget_previous_page), actions())
        act(R.string.widget_previous_page)
        assertPage(0)
        pages = 1
        rule.waitForIdle()
        assertEquals(emptyList<Int>(), actions())
    }

    @Test
    fun thePageSurvivesRecreation() {
        val restoration = StateRestorationTester(rule)
        restoration.setContent { Host() }
        square().performClick()
        assertPage(1)
        restoration.emulateSavedInstanceStateRestore()
        assertPage(1)
        square().performClick()
        assertPage(2)
    }

    @Test
    fun theSquareKeepsItsPageWhenItLosesOne() {
        rule.setContent { Host() }
        square().performClick()
        pages = 2
        assertPage(1)
        pages = 3
        square().performClick()
        assertPage(2)
        pages = 2
        assertPage(1)
        square().performClick()
        assertPage(0)
    }

    @Test
    fun aSquareIsAsHighAsWideAndItsNeighbourAsHighAsIt() {
        rule.setContent {
            Framed { WidgetRow(start = { Square() }, end = { FigureTile("Income", Modifier.testTag("pill")) { Text("1") } }) }
        }
        val square = square().getUnclippedBoundsInRoot()
        val pill = rule.onNodeWithTag("pill").getUnclippedBoundsInRoot()
        assertTrue("$square", square.bottom - square.top >= square.right - square.left - 0.5.dp)
        assertEquals(square.top.value, pill.top.value, 0.5f)
        assertEquals(square.bottom.value, pill.bottom.value, 0.5f)
        assertEquals("12dp apart", 12f, (pill.left - square.right).value, 0.5f)
    }

    @Test
    fun aWordThatDoesNotFitMakesOneColumn() {
        rule.setContent {
            Framed { WidgetRow(start = { Square("Donaudampfschifffahrtsgesellschaft") }, end = { FigureTile("Income", Modifier.testTag("pill")) { Text("1") } }) }
        }
        val square = square().getUnclippedBoundsInRoot()
        val pill = rule.onNodeWithTag("pill").getUnclippedBoundsInRoot()
        assertEquals("one under the other", 12f, (pill.top - square.bottom).value, 0.5f)
        assertEquals(320f, (square.right - square.left).value, 0.5f)
        assertEquals(320f, (pill.right - pill.left).value, 0.5f)
    }

    private fun square() = rule.onNodeWithTag("square")

    private fun assertPage(page: Int) {
        rule.waitForIdle()
        rule.onNode(hasText("Page $page", substring = true)).assertIsDisplayed()
        for (other in (0..2) - page) rule.onNode(hasText("Page $other", substring = true)).assertDoesNotExist()
    }

    private fun customActions() = square().fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty()

    /** What TalkBack offers, as the string ids of [R]. */
    private fun actions(): List<Int> = customActions().map { action ->
        listOf(R.string.widget_next_page, R.string.widget_previous_page).first { context.getString(it) == action.label }
    }

    private fun act(label: Int) {
        val action = customActions().single { it.label == context.getString(label) }
        rule.runOnIdle { assertTrue(action.action()) }
    }

    @Composable
    private fun Host() = Framed {
        Box(Modifier.fillMaxSize().horizontalSwipe(onPrevious = { previous++ }, onNext = { next++ }, enabled = true)) {
            Square(modifier = Modifier.requiredWidth(156.dp))
        }
    }

    @Composable
    private fun Square(title: String = "Page", modifier: Modifier = Modifier) {
        SwipeSquare(pages, rememberSquareState(), modifier.testTag("square"), onClick, onClickLabel = "Open") { page -> WidgetPage("$title $page") { Text("figure") } }
    }

    /** The room a 360dp screen leaves between its margins. */
    @Composable
    private fun Framed(content: @Composable () -> Unit) = PreviewTheme(dark = false, style = StyleId.NOTHING) {
        Box(Modifier.requiredWidth(320.dp)) { content() }
    }
}
