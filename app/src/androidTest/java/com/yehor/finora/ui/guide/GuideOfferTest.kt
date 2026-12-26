package com.yehor.finora.ui.guide

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.guide.GuideTopic
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Nora's offer on a page that is opened for the first time. */
@RunWith(AndroidJUnit4::class)
class GuideOfferTest {

    @get:Rule
    val rule = createComposeRule()

    private val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
    private val history = resources.getString(GuideTopic.HISTORY.chapter.title)
    private val accounts = resources.getString(GuideTopic.ACCOUNTS.chapter.title)

    private var page by mutableStateOf<GuideTopic?>(GuideTopic.HISTORY)
    private var free by mutableStateOf(true)
    private var closed by mutableStateOf(emptySet<GuideTopic>())
    private var never by mutableStateOf(false)
    private var opened: GuideTopic? = null

    private fun show() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PreviewTheme(dark = true) {
                GuideOfferPopup(
                    page,
                    due = page !in closed && !never,
                    free = free,
                    onOpen = { opened = it },
                    onClosed = { closed = closed + it },
                    onNever = { never = true },
                )
            }
        }
    }

    /** Long enough for the offer to come, or to go. */
    private fun settle() = rule.mainClock.advanceTimeBy(OFFER_AFTER_MS + 700)

    @Test
    fun itComesAfterThePageAndStays() {
        show()
        rule.mainClock.advanceTimeBy(OFFER_AFTER_MS / 2)
        rule.onNodeWithText(history).assertDoesNotExist()
        settle()
        rule.onNodeWithText(history).assertIsDisplayed()
        rule.mainClock.advanceTimeBy(60_000)
        rule.onNodeWithText(history).assertIsDisplayed()
        assertEquals("nothing was closed", emptySet<GuideTopic>(), closed)
    }

    @Test
    fun theButtonOpensTheChapter() {
        show()
        settle()
        rule.onNodeWithText(resources.getString(R.string.guide_card_show)).performClick()
        rule.mainClock.advanceTimeBy(200)
        assertEquals(GuideTopic.HISTORY, opened)
    }

    @Test
    fun theCrossClosesItForThisPageOnly() {
        show()
        settle()
        rule.onNodeWithContentDescription(resources.getString(R.string.guide_close)).performClick()
        settle()
        rule.onNodeWithText(history).assertDoesNotExist()
        assertEquals(setOf(GuideTopic.HISTORY), closed)
        page = GuideTopic.ACCOUNTS
        settle()
        rule.onNodeWithText(accounts).assertIsDisplayed()
    }

    @Test
    fun aSwipeDownIsTheCrossToo() {
        show()
        settle()
        rule.onNodeWithText(history).performTouchInput { swipeDown(startY = centerY, endY = centerY + 600f, durationMillis = 150) }
        settle()
        assertEquals(setOf(GuideTopic.HISTORY), closed)
    }

    @Test
    fun neverMeansNever() {
        show()
        settle()
        rule.onNodeWithText(resources.getString(R.string.guide_offer_never)).performClick()
        settle()
        rule.onNodeWithText(history).assertDoesNotExist()
        page = GuideTopic.ACCOUNTS
        settle()
        rule.onNodeWithText(accounts).assertDoesNotExist()
    }

    @Test
    fun leavingThePageClosesIt() {
        show()
        settle()
        page = null
        settle()
        assertEquals(setOf(GuideTopic.HISTORY), closed)
    }

    @Test
    fun whoeverPassesThroughGetsItTheNextTime() {
        show()
        rule.mainClock.advanceTimeBy(OFFER_AFTER_MS / 2)
        page = GuideTopic.ACCOUNTS
        settle()
        assertEquals(emptySet<GuideTopic>(), closed)
        rule.onNodeWithText(accounts).assertIsDisplayed()
    }

    @Test
    fun itStepsAsideForAMessage() {
        show()
        settle()
        free = false
        settle()
        rule.onNodeWithText(history).assertDoesNotExist()
        assertEquals("not closed, only aside", emptySet<GuideTopic>(), closed)
        free = true
        settle()
        rule.onNodeWithText(history).assertIsDisplayed()
    }
}
