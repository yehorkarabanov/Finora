package com.yehor.finora.designsystem.component.display

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinoraProgressTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun progressSizes() {
        rule.mainClock.autoAdvance = false // the spinner never idles
        rule.setContent {
            PreviewTheme(dark = false) {
                FinoraProgress(Modifier.testTag("default"))
                FinoraProgress(Modifier.testTag("small"), size = ProgressSize.Small)
            }
        }
        rule.onNodeWithTag("default").assertWidthIsEqualTo(40.dp).assertHeightIsEqualTo(40.dp)
        rule.onNodeWithTag("small").assertWidthIsEqualTo(16.dp).assertHeightIsEqualTo(16.dp)
    }

    @Test
    fun progressIsAnnouncedWithDescription() {
        rule.mainClock.autoAdvance = false
        rule.setContent { PreviewTheme(dark = false) { FinoraProgress(description = "Exporting") } }
        rule.onNodeWithContentDescription("Exporting").assertIsDisplayed()
    }
}
