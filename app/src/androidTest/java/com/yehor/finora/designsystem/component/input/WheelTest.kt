package com.yehor.finora.designsystem.component.input

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.platform.testTag
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class WheelTest {
    @get:Rule val rule = createComposeRule()

    private val items = (0..9).map { it.toString() }

    private fun stateIs(value: String) =
        SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, value)

    @Test
    fun followsExternalSelected() {
        var selected by mutableIntStateOf(0)
        rule.setContent {
            PreviewTheme(false) { Wheel(items, selected, { selected = it }, Modifier.testTag("w")) }
        }
        selected = 7
        rule.waitForIdle()
        rule.onNodeWithTag("w").assert(stateIs("7"))
    }

    @Test
    fun tapRowSelectsIt() {
        var selected by mutableIntStateOf(0)
        var last = -1
        rule.setContent {
            PreviewTheme(false) {
                Wheel(items, selected, { last = it; selected = it }, Modifier.testTag("w"))
            }
        }
        rule.onNodeWithText("2").performClick()
        rule.waitForIdle()
        assertEquals(2, last)
        rule.onNodeWithTag("w").assert(stateIs("2"))
    }

    @Test
    fun tapReportsOnlyTappedRow() {
        var selected by mutableIntStateOf(0)
        val calls = mutableListOf<Int>()
        rule.setContent {
            PreviewTheme(false) {
                Wheel(items, selected, { calls += it; selected = it }, Modifier.testTag("w"))
            }
        }
        rule.onNodeWithText("2").performClick()
        rule.waitForIdle()
        assertEquals(listOf(2), calls)
        rule.onNodeWithTag("w").assert(stateIs("2"))
    }

    @Test
    fun followsSelectionChangedMidAnimation() {
        val long = (0..49).map { it.toString() }
        var selected by mutableIntStateOf(0)
        rule.setContent {
            PreviewTheme(false) { Wheel(long, selected, { selected = it }, Modifier.testTag("w")) }
        }
        rule.mainClock.autoAdvance = false
        selected = 40
        repeat(6) { rule.mainClock.advanceTimeByFrame() }
        rule.onNodeWithTag("w").assert(!stateIs("0"))
        rule.onNodeWithTag("w").assert(!stateIs("40"))
        selected = 2
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.onNodeWithTag("w").assert(stateIs("2"))
    }

    @Test
    fun swipeDuringProgrammaticScrollReportsRestingRow() {
        val long = (0..49).map { it.toString() }
        var selected by mutableIntStateOf(0)
        rule.setContent {
            PreviewTheme(false) { Wheel(long, selected, { selected = it }, Modifier.testTag("w")) }
        }
        rule.mainClock.autoAdvance = false
        selected = 40
        repeat(6) { rule.mainClock.advanceTimeByFrame() }
        rule.onNodeWithTag("w").performTouchInput { swipeDown() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        val shown = rule.onNodeWithTag("w").fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        assertEquals(shown, selected.toString())
    }

    @Test
    fun startsOnSelected() {
        rule.setContent {
            PreviewTheme(false) { Wheel(items, 4, {}, Modifier.testTag("w")) }
        }
        rule.onNodeWithTag("w").assert(stateIs("4"))
    }
}
