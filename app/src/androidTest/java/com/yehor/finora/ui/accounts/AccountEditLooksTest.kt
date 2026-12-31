package com.yehor.finora.ui.accounts

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.model.StyleId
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
            Column { NameGroup(state, nameError, { state = state.copy(name = it) }, { currencyTaps++ }) }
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

    private fun SemanticsNodeInteraction.tap() {
        performClick()
        rule.waitForIdle()
    }
}
