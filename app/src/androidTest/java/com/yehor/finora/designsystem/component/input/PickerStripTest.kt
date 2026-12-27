package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.StyleId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The chosen one of a strip is always in view. */
@RunWith(AndroidJUnit4::class)
class PickerStripTest {
    @get:Rule
    val rule = createComposeRule()

    /** One from outside the strip takes the first place, where the one before it was. */
    @Test
    fun anotherOneInTheSamePlaceIsBroughtIntoView() {
        val rest = List(11) { "icon $it" }
        var chosen by mutableStateOf("first")
        rule.setContent {
            PreviewTheme(dark = true, style = StyleId.NOTHING) {
                Box(Modifier.width(300.dp)) {
                    PickerStrip(listOf(chosen) + rest, chosen, key = { it }) { item, _ -> Text(item, Modifier.size(80.dp)) }
                }
            }
        }
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(11)
        rule.runOnIdle { chosen = "second" }
        rule.waitForIdle()
        rule.onNodeWithText("second").assertIsDisplayed()
    }
}
