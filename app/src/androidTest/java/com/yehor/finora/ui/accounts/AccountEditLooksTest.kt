package com.yehor.finora.ui.accounts

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertAll
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.ui.common.ColorPalette
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The name and the currency of an account, where the name stands large under the icon and where it is a row of the card. */
class AccountEditLooksTest {
    @get:Rule val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var style by mutableStateOf(StyleId.FINORA)
    private var state by mutableStateOf(AccountFormState())
    private var nameError by mutableStateOf<Int?>(null)
    private var currencyTaps = 0

    private fun show() = rule.setContent {
        PreviewTheme(dark = false, style) {
            Column {
                NameGroup(state, nameError, { state = state.copy(name = it) }, { currencyTaps++ }, onColor = { state = state.copy(color = it) })
            }
        }
    }

    private fun inBoth(check: () -> Unit) = StyleId.entries.forEach {
        style = it
        rule.waitForIdle()
        check()
    }

    @Test
    fun theNameIsWhatWasTyped() {
        show()
        inBoth {
            state = AccountFormState()
            rule.onNode(hasSetTextAction()).performTextInput("Wallet")
            rule.waitForIdle()
            assertEquals("$style", "Wallet", state.name)
            rule.onNode(hasSetTextAction()).performTextReplacement("Cash")
            rule.waitForIdle()
            assertEquals("$style", "Cash", state.name)
        }
    }

    @Test
    fun aWrongNameIsExplained() {
        nameError = R.string.account_form_error_name_empty
        show()
        inBoth { rule.onNodeWithText(context.getString(R.string.account_form_error_name_empty)).assertIsDisplayed() }
    }

    @Test
    fun theCurrencyIsChosenFromItsRow() {
        show()
        inBoth { rule.onNode(hasText(context.getString(R.string.account_form_currency))).tap() }
        assertEquals(StyleId.entries.size, currencyTaps)
    }

    private fun swatch(argb: Long) = rule.onNodeWithContentDescription(context.getString(R.string.picker_color_item, ColorPalette.colors.indexOf(argb) + 1))

    @Test
    fun theColourIsChosenFromTheStrip() {
        style = StyleId.NOTHING
        show()
        // An account without a colour has the default one, and it is in view.
        swatch(ColorPalette.ACCOUNT_DEFAULT).assertIsDisplayed().assertIsSelected()
        val next = ColorPalette.colors[ColorPalette.colors.indexOf(ColorPalette.ACCOUNT_DEFAULT) + 1]
        swatch(next).assertHasClickAction().tap()
        assertEquals(next, state.color)
        swatch(next).assertIsDisplayed().assertIsSelected()
        swatch(ColorPalette.ACCOUNT_DEFAULT).assertIsNotSelected()
    }

    @Test
    fun everyColourIsOnTheStrip() {
        style = StyleId.NOTHING
        show()
        val strip = rule.onNode(hasScrollToIndexAction())
        listOf(ColorPalette.colors.lastIndex, 0).forEach {
            strip.performScrollToIndex(it)
            swatch(ColorPalette.colors[it]).tap()
            assertEquals(ColorPalette.colors[it], state.color)
            swatch(ColorPalette.colors[it]).assertIsDisplayed().assertIsSelected()
        }
    }

    /** The colour of an account that is edited comes a moment after the form. */
    @Test
    fun aStoredColourIsInViewAndTheSheetHasTheSame() {
        style = StyleId.NOTHING
        state = AccountFormState(isEdit = true)
        show()
        val stored = ColorPalette.colors[25]
        rule.runOnIdle { state = state.copy(loaded = true, color = stored) }
        swatch(stored).assertIsDisplayed().assertIsSelected()
        rule.onNodeWithContentDescription(context.getString(R.string.picker_icon) + ", " + context.getString(R.string.picker_color)).tap()
        rule.onNodeWithText(context.getString(R.string.picker_color)).tap()
        val description = context.getString(R.string.picker_color_item, 26)
        rule.onAllNodesWithContentDescription(description).assertCountEquals(2).assertAll(isSelected())
    }

    private fun SemanticsNodeInteraction.tap() {
        performClick()
        rule.waitForIdle()
    }
}
