package com.yehor.finora.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test

/** The names screens use follow the theme, also when it changes while the app is open. */
class StyleSwitchTest {

    @get:Rule
    val rule = createComposeRule()

    private val light = FinoraStyle.of(StyleId.FINORA, dark = false)

    /** A test or a lone popup without the theme still draws. */
    @Test
    fun withoutAThemeTheLightFinoraLookIsUsed() {
        var finance: FinanceColors? = null
        var onAccent = Color.Unspecified
        var style: FinoraStyle? = null
        rule.setContent {
            finance = MaterialTheme.finance
            onAccent = MaterialTheme.onAccent
            style = LocalFinoraStyle.current
        }
        rule.runOnIdle {
            assertEquals(light.finance, finance)
            assertEquals(light.palette.onAccent, onAccent)
            assertSame(light, style)
        }
    }
}
