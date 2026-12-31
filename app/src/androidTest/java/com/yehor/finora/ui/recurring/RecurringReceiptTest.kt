package com.yehor.finora.ui.recurring

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.recurring.RecurrenceUnit
import com.yehor.finora.domain.recurring.ScheduleDates
import com.yehor.finora.domain.recurring.ScheduleDraftError
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The form of a schedule where it is a keypad and a receipt. */
class RecurringReceiptTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val sample = previewSchedule()
    private val today = LocalDate.now()
    private var closed = 0
    private var saved = 0
    private var overflow = false
    private var form by mutableStateOf(
        RecurringFormState(accountId = sample.account.id, categoryId = sample.category?.id, firstDate = today.plusDays(2)),
    )

    private val display = SemanticsMatcher("the amount on the receipt") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Edit amount" }

    private fun state() = RecurringEditUiState(
        form = form,
        loading = false,
        accounts = listOf(PickableAccount(sample.account, isArchivedOriginal = false)),
        categories = listOfNotNull(sample.category),
        errors = if (form.name.isEmpty()) setOf(ScheduleDraftError.NAME_EMPTY) else emptySet(),
        preview = RecurringFormLogic.preview(form, today),
        isOverflow = overflow,
    )

    private fun show() {
        val callbacks = RecurringEditCallbacks(
            onBack = { closed++ },
            onNameChange = { form = form.copy(name = it) },
            onAmountChange = { form = form.copy(amountText = it) },
            onPresetChange = { form = form.copy(frequency = form.frequency.copy(preset = it)) },
            onCustomUnitChange = { form = form.copy(frequency = form.frequency.copy(customUnit = it)) },
            onCustomIntervalChange = { form = form.copy(frequency = form.frequency.copy(customIntervalText = it)) },
            onEndDateChange = { form = form.copy(endDate = it) },
            onSave = { saved++ },
        )
        rule.setContent { PreviewTheme(dark = true, style = StyleId.NOTHING) { RecurringEditContent(state(), callbacks) } }
    }

    private fun existing() {
        form = form.copy(
            name = "Rent",
            amountText = "850",
            original = OriginalSchedule(sample.account.id, sample.money.currency, sample.money, ScheduleDates.Anchor(form.firstDate, form.frequency.rule(), null, form.firstDate), null, active = true),
        )
    }

    private fun pressBack() {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        rule.waitForIdle()
    }

    @Test
    fun aNewOneIsTypedOnTheKeypadAndFinishedOnTheReceipt() {
        show()
        listOf("8", "5", "0").forEach { rule.onNodeWithText(it).performClick() }
        rule.onNodeWithText("Next").performClick()
        rule.onNode(display).assertIsDisplayed()
        rule.onNodeWithText("Every month").assertIsDisplayed()
        rule.onNodeWithText("Enter a name").assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextInput("Rent")
        rule.onNodeWithText("Add recurring expense").assertIsEnabled().performClick()
        assertEquals("850" to "Rent", form.amountText to form.name)
        assertEquals(1, saved)
    }

    @Test
    fun anIntervalOfItsOwnIsSaidInTheHead() {
        existing()
        show()
        rule.onNodeWithContentDescription("Custom").performScrollTo().performClick()
        rule.onNodeWithText("Weeks").performScrollTo().performClick()
        assertEquals(RecurrenceUnit.WEEK, form.frequency.customUnit)
        rule.runOnIdle { form = form.copy(frequency = form.frequency.copy(customIntervalText = "2")) }
        rule.onNodeWithText("Every 2 weeks").assertExists()
    }

    @Test
    fun aStartInThePastSaysWhatIsCreatedAtOnce() {
        form = form.copy(name = "Rent", amountText = "850", firstDate = today.minusDays(3), endDate = today.plusYears(1))
        show()
        rule.onNodeWithText("Next").performClick()
        rule.onNodeWithText("1 will be created now").assertExists()
        rule.onNodeWithContentDescription("Clear end date").performScrollTo().performClick()
        assertEquals(null, form.endDate)
    }

    @Test
    fun anAmountThatDoesNotFitIsExplainedOnTheReceipt() {
        existing()
        overflow = true
        // The keypad behind the paper says it as well.
        rule.setContent { PreviewTheme(dark = true, style = StyleId.NOTHING) { Column { RecurringReceipt(state(), RecurringEditCallbacks(), today, {}, {}, {}) } } }
        rule.onNodeWithText(InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.recurring_form_error_overflow)).assertIsDisplayed()
    }

    @Test
    fun anExistingOneOpensOnItsReceiptAndBackAsksToClose() {
        existing()
        show()
        rule.onNode(display).assertIsDisplayed()
        // Back on its keypad forgets what was typed there and shows the receipt again.
        rule.onNode(display).performClick()
        rule.onNodeWithText("7").performClick()
        assertEquals("8507", form.amountText)
        pressBack()
        assertEquals("850" to 0, form.amountText to closed)
        rule.onNode(display).assertIsDisplayed()
    }
}
