package com.yehor.finora.designsystem.component.dialog

import android.view.KeyEvent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinoraAlertTest {

    @get:Rule
    val rule = createComposeRule()

    private val cancel: String
        get() = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.action_cancel)

    @Test
    fun `cancel calls onDismiss`() {
        var confirmed = 0
        var dismissed = 0
        rule.setContent {
            PreviewTheme(false) {
                FinoraAlert(
                    "Delete?",
                    onConfirm = { confirmed++ },
                    onDismiss = { dismissed++ },
                    confirmLabel = "Delete",
                    destructive = true,
                )
            }
        }
        rule.onNodeWithText(cancel).performClick()
        assertEquals(1, dismissed)
        assertEquals(0, confirmed)
    }

    @Test
    fun `confirm calls onConfirm`() {
        var confirmed = 0
        var dismissed = 0
        rule.setContent {
            PreviewTheme(false) {
                FinoraAlert("Delete?", { confirmed++ }, { dismissed++ }, "Delete", destructive = true)
            }
        }
        rule.onNodeWithText("Delete").performClick()
        assertEquals(1, confirmed)
        assertEquals(0, dismissed)
    }

    @Test
    fun `null dismissLabel removes the second button`() {
        rule.setContent {
            PreviewTheme(false) {
                FinoraAlert("Saved", {}, {}, "OK", dismissLabel = null)
            }
        }
        rule.onNodeWithText("OK").assertIsDisplayed()
        rule.onNodeWithText(cancel).assertDoesNotExist()
    }

    @Test
    fun `back dismisses without confirming`() {
        var confirmed = 0
        var dismissed = 0
        rule.setContent {
            PreviewTheme(false) {
                FinoraAlert("Delete?", { confirmed++ }, { dismissed++ }, "Delete", destructive = true)
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("Delete?").assertIsDisplayed()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        rule.waitForIdle()
        assertEquals(1, dismissed)
        assertEquals(0, confirmed)
    }

    @Test
    fun `long body keeps actions visible`() {
        rule.setContent {
            PreviewTheme(false) {
                FinoraAlert(
                    "Pick",
                    {},
                    {},
                    "OK",
                    body = { Column { repeat(80) { Text("Row $it") } } },
                )
            }
        }
        rule.onNodeWithText("OK").assertIsDisplayed()
        rule.onNodeWithText(cancel).assertIsDisplayed()
    }
}
