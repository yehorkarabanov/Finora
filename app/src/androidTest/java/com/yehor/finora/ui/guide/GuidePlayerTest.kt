package com.yehor.finora.ui.guide

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GuidePlayerTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val chapter: GuideChapter = GuideTopic.EXPENSE.chapter
    private var step by mutableIntStateOf(0)
    private var done = 0
    private var tried: GuideAction? = null

    private fun text(id: Int) = context.getString(id)

    /** As it is drawn: with its short words kept off the ends of lines. */
    private fun title(id: Int, longest: Int = 24) = withShortWordsKept(text(id), longest)

    private fun show(size: DpSize? = null, fontScale: Float = 1f) {
        rule.setContent {
            PreviewTheme(dark = true) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    Box(if (size != null) Modifier.requiredSize(size) else Modifier) {
                        GuidePlayer(
                            chapter = chapter,
                            step = step,
                            onStep = { step = it },
                            doneLabel = "end",
                            onDone = { done++ },
                            onClose = {},
                            action = chapter.action,
                            onAction = { tried = it },
                        )
                    }
                }
            }
        }
    }

    @Test
    fun theButtonsWalkThroughTheChapter() {
        show()
        rule.onNodeWithContentDescription(text(R.string.guide_previous)).assertIsNotEnabled()
        chapter.steps.dropLast(1).forEach {
            rule.onNodeWithText(title(it.title)).assertIsDisplayed()
            rule.onNodeWithText(text(R.string.guide_next)).performClick()
        }
        rule.onNodeWithText(title(chapter.steps.last().title)).assertIsDisplayed()
        rule.onNodeWithContentDescription(text(R.string.guide_previous)).performClick()
        rule.runOnIdle { assertEquals(chapter.steps.lastIndex - 1, step) }
        rule.onNodeWithText(text(R.string.guide_next)).performClick()
        rule.onNodeWithText("end").performClick()
        rule.runOnIdle { assertEquals(1, done) }
    }

    @Test
    fun theLastStepOffersToTryIt() {
        step = chapter.steps.lastIndex
        show()
        rule.onNodeWithText(text(GuideAction.ADD_EXPENSE.label)).performClick()
        rule.runOnIdle { assertEquals(GuideAction.ADD_EXPENSE, tried) }
    }

    /** The words of the other steps only keep the room: a screen reader finds the current ones, whole from the start. */
    @Test
    fun aScreenReaderFindsOnlyTheCurrentWords() {
        show()
        rule.onNode(hasContentDescription(context.getString(chapter.steps[0].text, text(R.string.transaction_kind_expense)))).assertExists()
        rule.onNode(hasText(title(chapter.steps[1].title))).assertDoesNotExist()
        // The drawn phone is a picture: none of its tabs is there to be read or pressed.
        rule.onNode(hasText(text(R.string.nav_accounts))).assertDoesNotExist()
        rule.onNode(hasContentDescription(text(R.string.nav_accounts))).assertDoesNotExist()
    }

    @Test
    fun aSmallPhoneWithLargeTextKeepsTheWordsAndTheButtons() {
        step = chapter.steps.lastIndex
        show(DpSize(320.dp, 600.dp), fontScale = 2f)
        rule.onNodeWithText("end").assertIsDisplayed()
        rule.onNodeWithText(text(GuideAction.ADD_EXPENSE.label)).assertIsDisplayed()
        rule.onNodeWithText(title(chapter.steps.last().title, longest = 14)).assertIsDisplayed()
    }
}
