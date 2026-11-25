package com.yehor.finora.designsystem.component.input

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class TimeWheelTest {
    @get:Rule val rule = createComposeRule()

    private fun stateIs(value: String) =
        SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, value)

    @Test
    fun showsTwoDigitValues() {
        rule.setContent { PreviewTheme(false) { TimeWheel(9, 5, { _, _ -> }) } }
        rule.onNode(hasContentDescription("Hours")).assert(stateIs("09"))
        rule.onNode(hasContentDescription("Minutes")).assert(stateIs("05"))
    }

    @Test
    fun tapMinuteReportsBoth() {
        var last: Pair<Int, Int>? = null
        var h by mutableIntStateOf(9)
        var m by mutableIntStateOf(5)
        rule.setContent {
            PreviewTheme(false) {
                TimeWheel(h, m, { nh, nm -> h = nh; m = nm; last = nh to nm })
            }
        }
        rule.onNode(hasText("06") and hasAnyAncestor(hasContentDescription("Minutes"))).performClick()
        rule.waitForIdle()
        assertEquals(9 to 6, last)
    }
}
