package com.yehor.finora.designsystem.component

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.display.EmptyState
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.model.StyleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EmptyStateTest {
    @get:Rule
    val rule = createComposeRule()

    private var added = 0
    private val button = rule.onNode(hasText("Add tag") and hasClickAction())

    /** How far the button is from the end of the page. */
    private fun under(style: StyleId): Float {
        rule.setContent {
            PreviewTheme(dark = true, style = style) {
                EmptyState(AppIcons.Tag, "No tags yet", "Tags group transactions", Modifier.requiredSize(320.dp, 500.dp).testTag("page"), "Add tag", { added++ })
            }
        }
        rule.onNodeWithText("No tags yet").assertIsDisplayed()
        button.assertIsDisplayed().performClick()
        assertEquals(1, added)
        return (rule.onNodeWithTag("page").getUnclippedBoundsInRoot().bottom - button.getUnclippedBoundsInRoot().bottom).value
    }

    @Test
    fun theButtonIsAtTheBottomInALookWithDots() = assertEquals(FinoraSpacing.xl.value, under(StyleId.NOTHING), 1f)

    @Test
    fun elsewhereItStandsUnderTheWords() {
        val under = under(StyleId.FINORA)
        assertTrue("$under", under > 100f)
    }
}
