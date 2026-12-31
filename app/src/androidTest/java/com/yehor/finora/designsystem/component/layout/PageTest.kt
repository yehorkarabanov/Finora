package com.yehor.finora.designsystem.component.layout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.ui.operations.KeypadScreen
import com.yehor.finora.ui.security.LockScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** What opens over the app must not let a tap through to the buttons below it. */
class PageTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun aPageStopsTouches() = assertEquals(0, clicksBelow { Page(Modifier.fillMaxSize()) {} })

    /** Away from its texts and its button. */
    @Test
    fun theLockScreenStopsTouches() = assertEquals(0, clicksBelow({ topLeft + Offset(5f, 5f) }) { LockScreen(onUnlock = {}) })

    @Test
    fun theKeypadPageStopsTouches() = assertEquals(
        0,
        clicksBelow { KeypadScreen(topBar = {}, amount = {}, keypad = {}, ctaLabel = "Next", ctaEnabled = true, onCta = {}) },
    )

    @Test
    fun aBackgroundLetsTouchesThrough() = assertEquals(1, clicksBelow { Box(Modifier.fillMaxSize().pageBackground()) })

    /** Taps once on [piece], which covers a button, and counts what the button got. */
    private fun clicksBelow(at: TouchInjectionScope.() -> Offset = { center }, piece: @Composable () -> Unit): Int {
        var clicks = 0
        rule.setContent {
            PreviewTheme(dark = false) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().clickable { clicks++ })
                    piece()
                }
            }
        }
        rule.onRoot().performTouchInput { click(at()) }
        return rule.runOnIdle { clicks }
    }
}
