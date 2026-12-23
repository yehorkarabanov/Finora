package com.yehor.finora.designsystem.component.list

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationRowTest {

    @get:Rule
    val rule = createComposeRule()

    private var clicks = 0

    private fun show(enabled: Boolean = true) {
        rule.setContent {
            PreviewTheme(dark = false) {
                NavigationRow(AppIcons.Data, "Data", { clicks++ }, subtitle = "Backup and export", enabled = enabled)
            }
        }
    }

    @Test
    fun navigationRowIsOneButton() {
        show()
        rule.onNodeWithText("Data")
            .assertTextEquals("Data", "Backup and export")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assertHeightIsAtLeast(64.dp)
            .performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun disabledNavigationRowIgnoresTaps() {
        show(enabled = false)
        rule.onNodeWithText("Data").assertIsNotEnabled().performTouchInput { click() }
        assertEquals(0, clicks)
    }
}
