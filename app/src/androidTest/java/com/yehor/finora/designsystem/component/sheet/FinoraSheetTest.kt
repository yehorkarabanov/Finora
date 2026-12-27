package com.yehor.finora.designsystem.component.sheet

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.layout.TouchGlowArea
import com.yehor.finora.designsystem.motion.LocalTouches
import com.yehor.finora.designsystem.motion.Touches
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.StyleId
import com.yehor.finora.designsystem.withAnimations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test

class FinoraSheetTest {

    @get:Rule
    val rule = createComposeRule()

    /** It is a window of its own: the page under it does not see the finger that ends what lights up in here. */
    @Test
    fun aTouchInASheetIsSeenInTheSheet() = withAnimations(on = true) {
        var page: Touches? = null
        var sheet: Touches? = null
        rule.setContent {
            PreviewTheme(dark = true, style = StyleId.NOTHING) {
                TouchGlowArea(enabled = true) {
                    val around = LocalTouches.current
                    SideEffect { page = around }
                    FinoraSheet(onDismiss = {}) {
                        val own = LocalTouches.current
                        SideEffect { sheet = own }
                        Box(Modifier.size(80.dp).testTag("inside"))
                    }
                }
            }
        }
        rule.waitForIdle()
        assertNotEquals(page, sheet)
        rule.onNodeWithTag("inside").performTouchInput { click() }
        rule.runOnIdle { assertEquals(1, sheet!!.count) }
    }
}
