package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.ui.operations.KeypadScreen
import com.yehor.finora.ui.operations.NumberPad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** However small the screen is, a key stays large enough for a finger. */
class KeypadSizeTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun keysAndNextFitTheSmallestScreen() {
        var calculator by mutableStateOf(false)
        rule.setContent {
            PreviewTheme(dark = false, style = StyleId.NOTHING) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    Box(Modifier.testTag(SCREEN).requiredSize(360.dp, 640.dp)) {
                        KeypadScreen(
                            topBar = { Box(Modifier.height(48.dp)) },
                            amount = {},
                            keypad = { layout ->
                                NumberPad(".", true, {}, {}, Modifier.testTag(PAD), layout.keyHeight, calculator)
                            },
                            ctaLabel = "Next",
                            ctaEnabled = true,
                            onCta = {},
                        )
                    }
                }
            }
        }
        for ((pad, count) in listOf(false to 12, true to 20)) {
            calculator = pad
            rule.waitForIdle()
            val keys = rule.onAllNodes(hasClickAction() and hasAnyAncestor(hasTestTag(PAD)))
            assertEquals(count, keys.fetchSemanticsNodes().size)
            for (i in 0 until count) {
                val key = keys[i].getUnclippedBoundsInRoot()
                assertTrue("$pad $i: $key", key.bottom - key.top >= 47.5.dp && key.right - key.left >= 47.5.dp)
            }
            val next = rule.onNodeWithText("Next").assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("$next", next.bottom <= rule.onNodeWithTag(SCREEN).getUnclippedBoundsInRoot().bottom)
        }
    }

    private companion object {
        const val SCREEN = "screen"
        const val PAD = "pad"
    }
}
