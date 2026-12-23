package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinoraTextFieldTest {

    @get:Rule
    val rule = createComposeRule()

    private var value by mutableStateOf("")
    private var done = 0
    private var lateError by mutableStateOf<String?>(null)

    private fun show(error: String? = null, reserveErrorLine: Boolean = false) {
        rule.setContent {
            PreviewTheme(dark = false) {
                FinoraTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = "Name",
                    error = error ?: lateError,
                    reserveErrorLine = reserveErrorLine,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    onImeAction = { done++ },
                )
            }
        }
    }

    @Test
    fun errorTextIsShownAndAnnounced() {
        show(error = "Too long")
        rule.onNodeWithText("Too long", useUnmergedTree = true).assertIsDisplayed()
        rule.onNode(hasSetTextAction()).assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Too long"))
    }

    @Test
    fun labelNamesTheField() {
        show()
        rule.onNodeWithText("Name").assert(hasSetTextAction())
    }

    @Test
    fun typingAndDoneReachTheOwner() {
        show()
        rule.onNode(hasSetTextAction()).performTextInput("Food")
        rule.waitForIdle()
        assertEquals("Food", value)
        rule.onNode(hasSetTextAction()).performImeAction()
        assertEquals(1, done)
    }

    @Test
    fun reservedErrorLineKeepsTheHeight() {
        show(reserveErrorLine = true)
        val before = rule.onNode(hasSetTextAction()).getUnclippedBoundsInRoot().height
        lateError = "Too long"
        rule.waitForIdle()
        rule.onNodeWithText("Too long", useUnmergedTree = true).assertIsDisplayed()
        rule.onNode(hasSetTextAction()).assertHeightIsEqualTo(before)
    }
}
