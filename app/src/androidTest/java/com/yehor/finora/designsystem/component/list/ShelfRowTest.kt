package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.yehor.finora.designsystem.component.input.FieldHead
import com.yehor.finora.designsystem.component.input.FormTextRow
import com.yehor.finora.designsystem.component.input.Shortcut
import com.yehor.finora.designsystem.component.input.ShortcutRow
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.nothing.receipt.ReceiptPaper
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.model.StyleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The rows of a form, in a sheet and as print on a receipt. */
class ShelfRowTest {
    @get:Rule
    val rule = createComposeRule()

    private var onPaper by mutableStateOf(false)
    private var taps = 0

    private val outcome = RowOutcome("312.00 $ → 257.55 $ after saving", "Left", "257.55 $", belowZero = false, before = 31_200, change = -5_445, strip = true)

    private fun show(fontScale: Float = 1f, content: @Composable () -> Unit) = rule.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            Column(Modifier.requiredWidth(280.dp).verticalScroll(rememberScrollState())) {
                if (onPaper) {
                    PreviewTheme(dark = false, StyleId.NOTHING) { ReceiptPaper(listOf(content)) }
                } else {
                    PreviewTheme(dark = false, StyleId.FINORA) { Column { content() } }
                }
            }
        }
    }

    private fun layOnPaper() = rule.runOnIdle { onPaper = true }
    private fun node(text: String) = rule.onNodeWithText(text, useUnmergedTree = true)
    private fun bounds(text: String) = node(text).getUnclippedBoundsInRoot()
    private fun arrows() = rule.onAllNodesWithTag(ROW_ARROW, useUnmergedTree = true).fetchSemanticsNodes().size
    private fun assertComplete(text: String) {
        val layout = mutableListOf<TextLayoutResult>().also { node(text).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single()
        assertFalse(text, (0 until layout.lineCount).any { layout.isLineEllipsized(it) })
        assertEquals(text.length, layout.getLineEnd(layout.lineCount - 1))
    }

    @Test
    fun aRowThatCanBePressedHasAnArrowOnAReceipt() {
        show { ShelfRow({}, "Account", onClick = {}, trailing = { ShelfValue("Card") }) }
        rule.runOnIdle { }
        assertEquals("in a sheet its value says enough", 0, arrows())
        layOnPaper()
        rule.runOnIdle { }
        assertEquals(1, arrows())
    }

    @Test
    fun aRowThatCannotHasNone() {
        show { ShelfRow({}, "Split", onClick = null, trailing = { ShelfValue("Card") }) }
        assertEquals(0, arrows())
        layOnPaper()
        rule.runOnIdle { }
        assertEquals(0, arrows())
    }

    @Test
    fun aRowWithoutAValueHasAnArrowInBoth() {
        show { ShelfRow({}, "Category", onClick = {}, trailing = { ShelfSign() }) }
        assertEquals(1, arrows())
        layOnPaper()
        rule.runOnIdle { }
        assertEquals(1, arrows())
    }

    @Test
    fun theOutcomeIsOneLineInASheetAndANumberOnAReceipt() {
        show { ShelfRow({}, "Account", onClick = {}, outcome = outcome, trailing = { ShelfValue("Card") }) }
        node(outcome.line).assertExists()
        node("Left").assertDoesNotExist()
        layOnPaper()
        node(outcome.line).assertDoesNotExist()
        node("Left").assertIsDisplayed()
        node("257.55 $").assertIsDisplayed()
        assertEquals("under the value", bounds("Card").right.value, bounds("257.55 $").right.value, 1f)
    }

    @Test
    fun anErrorAndTheOutcomeAreBothThereOnAReceipt() {
        show { ShelfRow({}, "From", onClick = {}, supporting = "Choose different accounts", supportingIsError = true, outcome = outcome) }
        node("Choose different accounts").assertExists()
        node(outcome.line).assertDoesNotExist()
        layOnPaper()
        node("Choose different accounts").assertIsDisplayed()
        node("257.55 $").assertIsDisplayed()
    }

    @Test
    fun aLongValueWrapsOnAReceipt() {
        val name = "The account of the whole family for the big house by the lake"
        assertTrue(name.length >= 60)
        show { ShelfRow({}, "Account", onClick = {}, tint = Color.Red, trailing = { ShelfValue(name); ShelfAside("312.00 $") }) }
        layOnPaper()
        assertComplete(name)
        assertComplete("312.00 $")
        assertTrue("the balance is under the name", bounds("312.00 $").top >= bounds(name).bottom - 1.dp)
    }

    @Test
    fun atLargeTextTheLabelIsAboveTheValue() {
        show(fontScale = 2f) { ShelfRow({}, "Account", onClick = {}, outcome = outcome, trailing = { ShelfValue("Card for every day") }) }
        layOnPaper()
        assertTrue(bounds("Card for every day").top >= bounds("Account").bottom - 1.dp)
        assertTrue(bounds("257.55 $").top >= bounds("Left").bottom - 1.dp)
        listOf("Account", "Card for every day", "Left", "257.55 $").forEach(::assertComplete)
    }

    @Test
    fun everyRowIsAtLeast48dp() {
        show { Box(Modifier.testTag("row")) { ShelfRow({}, "Account", onClick = { taps++ }, trailing = { ShelfValue("Card") }) } }
        listOf(false, true).forEach { paper ->
            rule.runOnIdle { onPaper = paper; taps = 0 }
            assertTrue(rule.onNodeWithTag("row").getUnclippedBoundsInRoot().height >= 48.dp)
            rule.onNodeWithTag("row").performTouchInput { click(Offset(2f, centerY)) }
            rule.runOnIdle { assertEquals("at the left edge, paper=$paper", 1, taps) }
        }
    }

    @Test
    fun aNoteHeadsAReceiptWithTheSameField() {
        var typed by mutableStateOf("")
        show {
            FormTextRow(
                icon = {}, label = "Shop or description", value = typed, onValueChange = { typed = it }, hint = "For example, Starbucks",
                singleLine = false, maxLines = 3, head = FieldHead("Today, 9:41") {}, notes = { Text("Too long") },
            )
        }
        node("Too long").assertExists()
        listOf(false, true).forEach { paper ->
            rule.runOnIdle { onPaper = paper; typed = "" }
            node("Shop or description").assertIsDisplayed()
            // In a sheet the date has a row of its own.
            if (paper) node("Today, 9:41").assertIsDisplayed() else node("Today, 9:41").assertDoesNotExist()
            rule.onNode(hasSetTextAction()).performTextInput("Novus")
            rule.runOnIdle { assertEquals("Novus", typed) }
        }
        assertTrue("under the text", bounds("Too long").top >= rule.onNode(hasSetTextAction()).getUnclippedBoundsInRoot().bottom)
    }

    @Test
    fun shortcutsAreChipsWithoutTheChosenOneOnAReceipt() {
        var chosen by mutableStateOf(0)
        show {
            ShortcutRow("Recent", listOf("Food", "Taxi", "Home").mapIndexed { i, name -> Shortcut(name, AppIcons.Tag, Color.Red, i == chosen) { chosen = i } })
        }
        node("Recent").assertExists()
        node("Food").assertExists()
        layOnPaper()
        node("Recent").assertDoesNotExist()
        node("Food").assertDoesNotExist()
        rule.onNodeWithText("Taxi").performTouchInput { click() }
        node("Food").assertIsDisplayed()
        node("Taxi").assertDoesNotExist()
    }
}
