package com.yehor.finora.ui.update

import android.view.KeyEvent
import androidx.annotation.StringRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UpdatePromptDialogTest {

    @get:Rule
    val rule = createComposeRule()

    private val events = mutableListOf<String>()

    private fun text(@StringRes id: Int, vararg args: Any): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)

    private fun show(fontScale: Float = 1f) = rule.setContent {
        PreviewTheme(dark = false) {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                UpdatePromptDialog(
                    current = "1.3.0",
                    latest = "1.4.0",
                    onOpenRelease = { events += "open" },
                    onLater = { events += "later" },
                    onNeverShowAgain = { events += "never" },
                )
            }
        }
    }

    @Test
    fun eachButtonDoesItsOwnThing() {
        show()
        rule.onNodeWithText(text(R.string.update_prompt_title, "1.4.0")).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.settings_update_action)).performClick()
        rule.onNodeWithText(text(R.string.update_prompt_later)).performClick()
        rule.onNodeWithText(text(R.string.update_prompt_never)).performClick()
        assertEquals(listOf("open", "later", "never"), events)
    }

    @Test
    fun backMeansLater() {
        show()
        rule.waitForIdle()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        rule.waitForIdle()
        assertEquals(listOf("later"), events)
    }

    @Test
    fun allActionsStayOnScreenAtDoubleFontSize() {
        show(fontScale = 2f)
        rule.onNodeWithText(text(R.string.settings_update_action)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.update_prompt_later)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.update_prompt_never)).assertIsDisplayed()
    }
}
