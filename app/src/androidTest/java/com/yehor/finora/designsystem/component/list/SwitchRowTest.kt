package com.yehor.finora.designsystem.component.list

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SwitchRowTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun tappingTheTitleTogglesTheRowWhichIsASwitch() {
        var checked by mutableStateOf(false)
        rule.setContent {
            PreviewTheme(dark = false) { SwitchRow("Compare", checked, { checked = it }) }
        }
        val row = rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
        row.assertIsOff()
        rule.onNodeWithText("Compare").performClick()
        row.assertIsOn()
    }
}
