package com.yehor.finora.ui.guide

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.guide.GuideTopic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Nora's offer on a page that is opened for the first time. */
@RunWith(AndroidJUnit4::class)
class PageOfferTest {

    @get:Rule
    val rule = createComposeRule()

    private val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
    private val title = withShortWordsKept(resources.getString(GuideTopic.HISTORY.chapter.title), 24)

    private var allowed by mutableStateOf(true)
    private var offered by mutableStateOf(false)
    private var opened = 0

    private fun show(restorer: StateRestorationTester? = null) {
        rule.mainClock.autoAdvance = false
        val page: @Composable () -> Unit = {
            PreviewTheme(dark = true) {
                PageOffer(
                    GuideTopic.HISTORY,
                    isNews = !offered,
                    allowed = allowed,
                    onOpen = { opened++ },
                    onOffered = { offered = true },
                    onNever = { allowed = false },
                )
            }
        }
        if (restorer != null) restorer.setContent(page) else rule.setContent(page)
    }

    private fun settle() = rule.mainClock.advanceTimeBy(700)

    @Test
    fun itIsThereAtOnceAndStaysForTheVisit() {
        show()
        rule.onNodeWithText(title).assertIsDisplayed()
        rule.mainClock.advanceTimeBy(60_000)
        assertTrue("made by now", offered)
        rule.onNodeWithText(title).assertIsDisplayed()
    }

    @Test
    fun whoeverPassesThroughGetsItTheNextTime() {
        show()
        rule.mainClock.advanceTimeBy(NOTICED_AFTER_MS / 2)
        assertFalse(offered)
    }

    @Test
    fun aPageThatWasOfferedStaysQuiet() {
        offered = true
        show()
        settle()
        rule.onNodeWithText(title).assertDoesNotExist()
    }

    @Test
    fun theCrossClosesItAtOnce() {
        show()
        rule.onNodeWithContentDescription(resources.getString(R.string.guide_close)).performClick()
        settle()
        rule.onNodeWithText(title).assertDoesNotExist()
        assertTrue(offered)
        assertTrue("only here", allowed)
    }

    @Test
    fun theButtonOpensTheChapter() {
        show()
        rule.onNodeWithText(resources.getString(R.string.guide_card_show)).performClick()
        rule.mainClock.advanceTimeBy(200)
        assertEquals(1, opened)
    }

    @Test
    fun neverEndsAllOffers() {
        show()
        rule.onNodeWithText(resources.getString(R.string.guide_offer_never)).performClick()
        settle()
        assertFalse(allowed)
        rule.onNodeWithText(title).assertDoesNotExist()
    }

    @Test
    fun itSurvivesARotation() {
        val restorer = StateRestorationTester(rule)
        show(restorer)
        rule.mainClock.advanceTimeBy(NOTICED_AFTER_MS + 500)
        assertTrue(offered)
        restorer.emulateSavedInstanceStateRestore()
        settle()
        rule.onNodeWithText(title).assertIsDisplayed()
    }
}
