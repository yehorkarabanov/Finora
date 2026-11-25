package com.yehor.finora.designsystem.component.button

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ButtonsTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun actionsHave48dpTargetsAndFire() {
        var n = 0
        rule.setContent {
            PreviewTheme(false) {
                Column {
                    TextAction("Undo", { n++ })
                    SecondaryButton("Skip", { n++ })
                    SoftButton("Restore", { n++ }, icon = AppIcons.Resume)
                }
            }
        }
        listOf("Undo", "Skip", "Restore").forEach {
            rule.onNodeWithText(it).assertHeightIsAtLeast(48.dp).performClick()
        }
        assertEquals(3, n)
    }

    @Test
    fun disabledTextActionIgnoresTaps() {
        var n = 0
        rule.setContent { PreviewTheme(false) { TextAction("Undo", { n++ }, enabled = false) } }
        rule.onNodeWithText("Undo").assertIsNotEnabled().performClick()
        assertEquals(0, n)
    }
}
