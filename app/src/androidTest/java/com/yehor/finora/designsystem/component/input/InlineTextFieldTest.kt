package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InlineTextFieldTest {

    @get:Rule
    val rule = createComposeRule()

    private var value by mutableStateOf("")
    private val reported = mutableListOf<String>()
    private val field get() = rule.onNode(hasSetTextAction())
    private fun config() = field.fetchSemanticsNode().config
    private fun fieldText() = config()[SemanticsProperties.EditableText].text

    private fun show(initial: String, transformation: InputTransformation? = null, echo: Boolean = true) {
        value = initial
        rule.setContent {
            PreviewTheme(dark = false) {
                InlineTextField(
                    value = value,
                    onValueChange = { reported += it; if (echo) value = it },
                    hint = "Hint",
                    inputTransformation = transformation,
                )
            }
        }
    }

    @Test
    fun typingInTheMiddleKeepsTheCursor() {
        show("tea")
        field.performTextInputSelection(TextRange(1))
        field.performTextInput("x")
        field.performTextInput("x")
        rule.waitForIdle()
        assertEquals("txxea", fieldText())
        assertEquals("txxea", value)
        assertEquals(TextRange(3), config()[SemanticsProperties.TextSelectionRange])
    }

    @Test
    fun lateValueDoesNotLoseCharacters() {
        show("", echo = false)
        listOf("a", "b", "c").forEach { field.performTextInput(it); rule.waitForIdle() }
        assertEquals(listOf("a", "ab", "abc"), reported)
        // The view model answers only now, one value at a time.
        listOf("a", "ab", "abc").forEach {
            value = it
            rule.waitForIdle()
            assertEquals("abc", fieldText())
        }
        assertEquals("nothing is reported twice", 3, reported.size)
    }

    @Test
    fun clearingFromOutsideEmptiesTheField() {
        show("tea")
        field.performTextInput("s")
        rule.waitForIdle()
        value = ""
        rule.waitForIdle()
        assertEquals("", fieldText())
    }

    @Test
    fun digitsOnlyRejectsLettersAndExtraDigits() {
        show("12", digitsOnly(3))
        field.performTextInputSelection(TextRange(2))
        field.performTextInput("a")
        rule.waitForIdle()
        assertEquals("12", fieldText())
        assertEquals("12", value)
        field.performTextInput("3")
        field.performTextInput("4")
        rule.waitForIdle()
        assertEquals("123", fieldText())
        assertEquals("the field never shows what the owner does not have", value, fieldText())
        assertTrue(value.length <= 3)
    }

    @Test
    fun hintIsShownOnlyWhenEmpty() {
        show("")
        rule.onNodeWithText("Hint", useUnmergedTree = true).assertIsDisplayed()
        field.performTextInput("a")
        rule.waitForIdle()
        rule.onNodeWithText("Hint", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun aMinusAnywhereChangesTheSignAndTheCursorStays() {
        show("250", MinusFlipsSign)
        field.performTextInputSelection(TextRange(2))
        field.performTextInput("-")
        rule.waitForIdle()
        assertEquals("-250", fieldText())
        assertEquals("-250", value)
        assertEquals(TextRange(3), config()[SemanticsProperties.TextSelectionRange])
        field.performTextInput("-")
        rule.waitForIdle()
        assertEquals("250", value)
        assertEquals(TextRange(2), config()[SemanticsProperties.TextSelectionRange])
    }
}
