package com.yehor.finora.ui.operations

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.EditorFixture
import com.yehor.finora.designsystem.theme.StyleId
import com.yehor.finora.designsystem.withAnimations
import com.yehor.finora.domain.model.CategoryType
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** A saved receipt tears off and flies away before the form closes or takes the next entry. */
class ReceiptSaveTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val editor = EditorFixture()

    @After
    fun tearDown() = editor.close()

    private val display = SemanticsMatcher("the amount on the receipt") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Edit amount" }
    private val before by lazy { count() }

    /** All operations in the database. */
    private fun count(): Int = editor.base.db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM operation").use { it.moveToFirst(); it.getInt(0) }

    private fun openReceipt(style: StyleId = StyleId.NOTHING, addAnother: Boolean = false) {
        editor.open(amount = "54.45")
        before
        rule.setContent { editor.New(style) }
        rule.onNodeWithText("Next").performClick()
        if (addAnother) rule.onNodeWithText("Add another after saving").performClick()
        rule.waitForIdle()
    }

    private fun openExisting() {
        editor.open()
        editor.open(edit = editor.base.coffee)
        before
        rule.setContent { editor.Existing() }
        rule.waitForIdle()
    }

    /** Presses the button and stops the clock on the frame in which the form knows that it is saved. */
    private fun saveAndStop(saved: (TransactionEditUiState) -> Boolean = { it.saved }) {
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Save expense").performClick()
        runFrames { saved(editor.form.state.value) }
        repeat(2) { rule.mainClock.advanceTimeByFrame() }
    }

    private fun runFrames(until: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!until()) {
            check(System.currentTimeMillis() < end) { "it did not happen" }
            rule.mainClock.advanceTimeByFrame()
            Thread.sleep(5)
        }
    }

    private fun play() {
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
    }

    @Test
    fun theFormClosesOnceThePaperIsGone() {
        openReceipt()
        saveAndStop()
        assertEquals("known at once", 1, editor.saves)
        rule.mainClock.advanceTimeBy(500)
        assertEquals("still flying", 0, editor.closes)
        rule.mainClock.advanceTimeBy(250)
        assertEquals(1, editor.closes)
        assertEquals(before + 1, count())
    }

    private fun printed() = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes()
        .flatMap { node -> node.config[SemanticsProperties.Text].map { it.text } }

    /** The money is on the way to the accounts already: what is printed as left must not take it off again. */
    @Test
    fun whatIsLeftStaysAsItWasSaved() {
        openReceipt()
        val printed = printed()
        val balance = editor.form.state.value.balances[editor.base.main]
        saveAndStop()
        rule.waitUntil(5_000) { editor.form.state.value.balances[editor.base.main] != balance }
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        assertEquals("still flying", 0, editor.closes)
        assertEquals(printed, printed())
    }

    @Test
    fun aTransferStaysAsItWasSaved() {
        openReceipt()
        // Not a tap: where the screen is narrow the modes scroll, and where it is wide there is nothing to scroll.
        rule.onNodeWithText("Transfer").performSemanticsAction(SemanticsActions.OnClick)
        rule.runOnUiThread {
            with(editor.transfer) { onSourceChange(editor.base.main); onDestChange(editor.base.denys); onSentChange("54.45") }
        }
        val own = runBlocking { editor.base.categories.create("Own transfer", CategoryType.TRANSFER, null, null, null) }
        rule.waitUntil(5_000) { editor.transfer.state.value.categories.any { it.id == own } }
        rule.runOnUiThread { editor.transfer.onCategoryChange(own) }
        rule.waitForIdle()
        assertTrue("${printed()} ${editor.transfer.state.value.errors}", "Save transfer" in printed())
        val printed = printed()
        val balance = editor.transfer.state.value.balances[editor.base.main]
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Save transfer").performClick()
        runFrames { editor.transfer.state.value.saved && editor.transfer.state.value.balances[editor.base.main] != balance }
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        assertEquals("still flying", 0, editor.closes)
        assertEquals(printed, printed())
    }

    @Test
    fun aSkippedPaymentDoesNotTear() {
        editor.open(amount = "54.45", suggestion = "bank-1")
        before
        rule.setContent { editor.New(filledIn = true) }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { editor.form.onSkipSuggestion() }
        runFrames { editor.form.state.value.saved }
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        assertEquals("nothing was saved, nothing flies", 1, editor.closes)
        assertEquals(before, count())
    }

    @Test
    fun theReceiptStaysWhenTheSaveIsRefused() {
        openReceipt()
        rule.runOnUiThread { editor.form.onDateChange(LocalDate.of(2026, 10, 1)) }
        rule.waitForIdle()
        val place = rule.onNode(display).fetchSemanticsNode().boundsInRoot
        rule.onNodeWithText("Save expense").performClick()
        rule.waitUntil(5_000) { editor.form.state.value.showOpeningOrderDialog }
        rule.waitForIdle()
        assertEquals(place, rule.onNode(display).fetchSemanticsNode().boundsInRoot)
        assertEquals(0, editor.saves + editor.closes)
        assertEquals(before, count())
    }

    @Test
    fun addAnotherFliesAwayWithTheOldAmount() {
        openReceipt(addAnother = true)
        saveAndStop { it.savedAnotherCount == 1 }
        rule.mainClock.advanceTimeBy(200)
        assertEquals("the form is ready for the next one", "", editor.form.state.value.amountText)
        rule.onNode(hasText("−54.45 zł")).assertExists()
        rule.onNodeWithText("Restaurants").assertExists()
        play()
        rule.waitUntil(5_000) { rule.onAllNodes(display).fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithText("Next").assertIsDisplayed()
        rule.onNodeWithText("−54.45 zł").assertDoesNotExist()
        assertEquals(0, editor.closes)
        assertEquals(before + 1, count())
    }

    @Test
    fun theNextReceiptIsThereAgain() {
        openReceipt(addAnother = true)
        rule.onNodeWithText("Save expense").performClick()
        rule.waitUntil(5_000) { editor.form.state.value.savedAnotherCount == 1 && rule.onAllNodes(display).fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithText("7").performClick()
        // Not a touch: the message "saved" lies over the button for a while.
        rule.onNodeWithText("Next").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.onNode(display).assertIsDisplayed()
        rule.onNode(hasText("−7 zł")).assertExists()
    }

    @Test
    fun twoTapsOnSaveWriteOneOperation() {
        openReceipt()
        rule.onNodeWithText("Save expense").performTouchInput { click(); advanceEventTime(60); click() }
        rule.waitUntil(5_000) { editor.closes == 1 }
        rule.waitForIdle()
        assertEquals(1, editor.closes)
        assertEquals(before + 1, count())
    }

    @Test
    fun backWhileItFliesClosesWithoutAQuestion() {
        openExisting()
        rule.runOnUiThread { editor.form.onDescriptionChange("Tea") }
        rule.waitForIdle()
        saveAndStop()
        rule.mainClock.advanceTimeBy(100)
        assertEquals(0, editor.closes)
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        assertEquals(1, editor.closes)
        rule.onNodeWithText("Leave without saving?").assertDoesNotExist()
        assertEquals("Tea", runBlocking { editor.base.transactions.observeTransaction(editor.base.coffee).first() }?.description)
    }

    @Test
    fun aTouchWhileItFliesEndsIt() {
        openReceipt()
        saveAndStop()
        rule.mainClock.advanceTimeBy(100)
        assertEquals(0, editor.closes)
        rule.onRoot().performTouchInput { click(Offset(centerX, 20f)) }
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        assertEquals(1, editor.closes)
        assertEquals(before + 1, count())
    }

    @Test
    fun deletingDoesNotTear() {
        openExisting()
        rule.runOnUiThread { editor.form.onDeleteRequest() }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { editor.form.onConfirmDelete() }
        runFrames { editor.form.state.value.saved }
        rule.mainClock.advanceTimeBy(400)
        assertEquals("gone like any closed receipt", 1, editor.closes)
        assertEquals(before - 1, count())
    }

    @Test
    fun withoutAnimationsItFades() = withAnimations(false) {
        openReceipt()
        saveAndStop()
        assertEquals("still fading", 0, editor.closes)
        rule.mainClock.advanceTimeBy(200)
        assertEquals(1, editor.closes)
    }

    @Test
    fun aSheetClosesAsBefore() {
        openReceipt(StyleId.FINORA)
        saveAndStop()
        assertEquals(1, editor.closes)
        assertEquals(1, editor.saves)
    }

    @Test
    fun aSaveOnTheKeypadDoesNotTear() {
        openExisting()
        rule.onNode(display).performClick()
        rule.waitForIdle()
        rule.onNodeWithText("7").performClick()
        saveAndStop()
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        assertEquals(1, editor.closes)
    }
}
