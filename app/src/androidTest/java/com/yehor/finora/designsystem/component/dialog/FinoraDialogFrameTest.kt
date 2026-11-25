package com.yehor.finora.designsystem.component.dialog

import android.view.KeyEvent
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.window.DialogProperties
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinoraDialogFrameTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `back is ignored when dismissOnBackPress is off`() {
        var dismissed = 0
        rule.setContent {
            PreviewTheme(false) {
                FinoraDialogFrame(
                    onDismiss = { dismissed++ },
                    properties = DialogProperties(dismissOnBackPress = false),
                ) { Text("Working") }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("Working").assertIsDisplayed()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        rule.waitForIdle()
        assertEquals(0, dismissed)
        rule.onNodeWithText("Working").assertIsDisplayed()
    }
}
