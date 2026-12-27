package com.yehor.finora.ui.recurring

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.StyleId
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class RecurringHeroTest {

    @get:Rule
    val rule = createComposeRule()

    /** Its amount is what the screen is about, so it is drawn, and still read as text. */
    @Test
    fun theAmountIsTheMainFigure() {
        rule.setContent { PreviewTheme(dark = false, style = StyleId.NOTHING) { RecurringHero(previewSchedule()) } }
        val node = rule.onNodeWithText("−1250.00 $", useUnmergedTree = true).fetchSemanticsNode()
        assertNull("written, not drawn", node.config.getOrNull(SemanticsActions.GetTextLayoutResult))
    }
}
