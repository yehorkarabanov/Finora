package com.yehor.finora.designsystem.component.menu

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinoraMenuTest {

    @get:Rule
    val rule = createComposeRule()

    private val more = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.action_more_options)
    private var edits = 0

    private fun showMenu() {
        rule.setContent {
            PreviewTheme(dark = false) {
                MoreMenuButton(
                    listOf(
                        MenuAction("Edit", AppIcons.Edit, { edits++ }),
                        MenuAction("Delete", AppIcons.Delete, {}, destructive = true),
                    ),
                )
            }
        }
    }

    @Test
    fun opensShowsItemsAndClosesAfterAChoice() {
        showMenu()
        rule.onNodeWithText("Edit").assertDoesNotExist()
        rule.onNodeWithContentDescription(more).performClick()
        rule.onNodeWithText("Delete").assertIsDisplayed()
        rule.onNodeWithText("Edit").performClick()
        rule.waitForIdle()
        assertEquals(1, edits)
        rule.onNodeWithText("Edit").assertDoesNotExist()
    }

    @Test
    fun itemsAreAtLeast48dpTall() {
        showMenu()
        rule.onNodeWithContentDescription(more).performClick()
        rule.onNodeWithText("Edit").assertHeightIsAtLeast(48.dp)
        rule.onNodeWithText("Delete").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun iconIsNotReadSeparately() {
        showMenu()
        rule.onNodeWithContentDescription(more).performClick()
        rule.onNodeWithText("Edit").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
    }
}
