package com.yehor.finora.ui.operations

import android.view.Window
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.EditorFixture
import com.yehor.finora.designsystem.theme.StyleId
import com.yehor.finora.designsystem.withAnimations
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The two steps of the editor when its details are a receipt. */
class ReceiptStageTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val editor = EditorFixture()

    @After
    fun tearDown() = editor.close()

    private val display = SemanticsMatcher("the amount on the receipt") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Edit amount" }

    /** A new expense of 54.45 on its receipt. */
    private fun openReceipt(style: StyleId = StyleId.NOTHING) {
        editor.open(amount = "54.45")
        rule.setContent { editor.New(style) }
        next()
    }

    private fun next() {
        rule.onNodeWithText("Next").performClick()
        rule.waitForIdle()
    }

    private fun pressBack() = InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)

    /** What a screen reader finds on the screen. */
    private fun spokenTexts(): List<String> {
        val root = InstrumentationRegistry.getInstrumentation().uiAutomation.rootInActiveWindow
        fun texts(node: AccessibilityNodeInfo): List<String> =
            listOfNotNull(node.text?.toString(), node.contentDescription?.toString()) + (0 until node.childCount).mapNotNull(node::getChild).flatMap(::texts)
        return texts(root)
    }

    private fun onReceipt() = rule.onAllNodes(display).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun nextShowsTheReceiptAndTheKeypadTakesNoTouches() {
        editor.open(amount = "54.45")
        rule.setContent { editor.New() }
        val key = rule.onNodeWithText("7").fetchSemanticsNode().boundsInRoot.center
        next()
        rule.onNode(display).assertIsDisplayed()
        assertTrue("the display is there for TalkBack", "54.45" in spokenTexts().joinToString())
        assertTrue("the keys are not", "7" !in spokenTexts())
        // Beside the paper, then on it: that one may open what the paper has there.
        listOf(Offset(4f, key.y), key).forEach { at -> rule.onRoot().performTouchInput { click(at) } }
        rule.runOnIdle { assertEquals("54.45", editor.form.state.value.amountText) }
    }

    @Test
    fun theAmountBackAndADragDownReturnToTheKeypad() {
        openReceipt()
        rule.runOnUiThread { editor.form.onDescriptionChange("Novus") }
        val ways = listOf<() -> Unit>(
            { rule.onNode(display).performClick() },
            ::pressBack,
            { rule.onNode(display).performTouchInput { swipeDown(startY = centerY, endY = centerY + 1_200f, durationMillis = 300) } },
        )
        ways.forEachIndexed { index, goBack ->
            goBack()
            rule.waitUntil(5_000) { !onReceipt() }
            assertEquals("way $index", 0, editor.closes)
            next()
            rule.onNode(hasText("Novus")).assertExists()
        }
    }

    @Test
    fun theTagsAreFoldedWhenItOpensAgain() = tagsFold(StyleId.NOTHING)

    @Test
    fun theTagsOfASheetAreFoldedWhenItOpensAgain() = tagsFold(StyleId.FINORA)

    private fun tagsFold(style: StyleId) {
        openReceipt(style)
        rule.onNodeWithText("Tags").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Done").assertExists()
        pressBack()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Done")).fetchSemanticsNodes().isEmpty() }
        next()
        rule.onNodeWithText("Done").assertDoesNotExist()
        rule.onNodeWithText("Tags").assertExists()
    }

    @Test
    fun aReceiptThatWasPulledStandsInItsPlaceAgain() {
        editor.open()
        editor.open(edit = editor.base.coffee)
        rule.setContent { editor.Existing() }
        rule.waitForIdle()
        val place = rule.onNode(display).fetchSemanticsNode().positionInRoot
        rule.mainClock.autoAdvance = false
        rule.onNode(display).performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, 12f), 40) }
            advanceEventTime(300)
            up()
        }
        rule.mainClock.advanceTimeByFrame()
        assertTrue("it is pulled", rule.onNode(display).fetchSemanticsNode().positionInRoot.y > place.y + 20f)
        rule.onNode(display).performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.autoAdvance = true
        rule.waitUntil(5_000) { !onReceipt() }
        pressBack()
        rule.waitUntil(5_000) { onReceipt() }
        rule.waitForIdle()
        assertEquals(place, rule.onNode(display).fetchSemanticsNode().positionInRoot)
    }

    @Test
    fun theKindCanBeChangedOnTheReceipt() {
        openReceipt()
        rule.onNodeWithText("Income").performClick()
        rule.waitForIdle()
        assertTrue(onReceipt())
        rule.runOnIdle {
            assertEquals(com.yehor.finora.domain.operation.TransactionKind.INCOME, editor.form.state.value.kind)
            assertEquals("54.45", editor.form.state.value.amountText)
        }
    }

    @Test
    fun aLongReceiptScrollsUnderAFixedFooter() {
        openReceipt()
        rule.onNodeWithText("Save expense").assertIsDisplayed()
        rule.onNodeWithText("Tags").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Save expense").assertIsDisplayed()
    }

    @Test
    fun theDescriptionStaysAboveTheKeyboard() {
        openReceipt()
        rule.onNode(hasSetTextAction()).performClick()
        fun keyboard() = ViewCompat.getRootWindowInsets(rule.activity.window.decorView)?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
        rule.waitUntil(5_000) { keyboard() > 0 }
        rule.waitForIdle()
        val field = rule.onNode(hasSetTextAction()).fetchSemanticsNode()
        assertTrue(field.positionInWindow.y + field.size.height <= rule.activity.window.decorView.height - keyboard())
        rule.onNode(hasSetTextAction()).assertIsDisplayed()
        // The keyboard moves by a clock of its own.
        rule.waitUntil("the button is above it", 5_000) {
            val save = rule.onNodeWithText("Save expense").fetchSemanticsNode()
            save.positionInWindow.y + save.size.height <= rule.activity.window.decorView.height - keyboard()
        }
        pressBack()
        rule.waitUntil(5_000) { keyboard() == 0 }
        rule.waitForIdle()
        assertTrue("only the keyboard is gone", onReceipt())
        rule.onNode(hasSetTextAction()).assertIsDisplayed()
    }

    @Test
    fun anExistingOperationIsAPageWithItsMenu() {
        editor.open()
        editor.open(edit = editor.base.coffee)
        rule.setContent { editor.Existing() }
        rule.waitForIdle()
        assertTrue(onReceipt())
        rule.onNodeWithText("Add another after saving").assertDoesNotExist()
        rule.onNodeWithContentDescription("More", substring = true, ignoreCase = true).performClick()
        rule.onNodeWithText("Duplicate").assertExists()
        rule.onNodeWithText("Delete").assertExists()
        pressBack()
        rule.waitForIdle()
        rule.runOnUiThread { editor.form.onDescriptionChange("Tea") }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.waitForIdle()
        assertEquals("asks first", 0, editor.closes)
        rule.onNodeWithText("Don't save").performClick()
        rule.waitUntil(5_000) { editor.closes == 1 }
    }

    @Test
    fun theBarIconsAreDarkOnTheLightKeypad() = assertBarIcons(StyleId.NOTHING, darkOverDetails = true)

    /** The sheet of the first look lies over a dimmed page. */
    @Test
    fun theBarIconsAreLightAgainOverTheSheet() = assertBarIcons(StyleId.FINORA, darkOverDetails = false)

    private fun assertBarIcons(style: StyleId, darkOverDetails: Boolean) {
        editor.open()
        editor.open(edit = editor.base.coffee)
        var window: Window? = null
        rule.setContent {
            Dialog(onDismissRequest = {}, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
                window = (LocalView.current.parent as DialogWindowProvider).window
                editor.Existing(style)
            }
        }
        fun darkIcons(): Boolean {
            rule.waitForIdle()
            return rule.runOnIdle { WindowCompat.getInsetsController(window!!, window!!.decorView).isAppearanceLightStatusBars }
        }
        assertEquals("over the details", darkOverDetails, darkIcons())
        rule.onNode(display).performClick()
        assertTrue("on the keypad", darkIcons())
        pressBack()
        assertEquals("over the details again", darkOverDetails, darkIcons())
    }

    @Test
    fun theBarIconsAreDarkOnALightPage() {
        editor.open()
        editor.open(edit = editor.base.coffee)
        var window: Window? = null
        rule.setContent {
            Dialog(onDismissRequest = {}, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
                window = (LocalView.current.parent as DialogWindowProvider).window
                editor.Existing()
            }
        }
        rule.waitForIdle()
        rule.runOnIdle { assertTrue(WindowCompat.getInsetsController(window!!, window!!.decorView).isAppearanceLightStatusBars) }
    }

    @Test
    fun turningThePhoneDoesNotPrintItAgain() {
        editor.open()
        editor.open(edit = editor.base.coffee)
        val restoration = StateRestorationTester(rule)
        restoration.setContent { editor.Existing() }
        rule.waitForIdle()
        // The end of the paper is what would still be missing.
        rule.onNodeWithText("Tags").performScrollTo()
        rule.mainClock.autoAdvance = false
        restoration.emulateSavedInstanceStateRestore()
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        rule.onNodeWithText("Tags").assertIsDisplayed()
        rule.mainClock.autoAdvance = true
    }

    @Test
    fun withoutAnimationsItIsThereAtOnce() = withAnimations(false) {
        editor.open(amount = "54.45")
        rule.setContent { editor.New() }
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Next").performClick()
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        rule.onNode(display).assertIsDisplayed()
        rule.mainClock.autoAdvance = true
    }
}
