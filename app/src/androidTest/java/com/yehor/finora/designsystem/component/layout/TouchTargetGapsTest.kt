package com.yehor.finora.designsystem.component.layout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.input.AmountPill
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.FormTextRow
import com.yehor.finora.designsystem.component.input.SmallPill
import com.yehor.finora.designsystem.component.list.ChipsRow
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ReorderHandle
import com.yehor.finora.designsystem.component.list.RowChip
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.list.ShelfRow
import com.yehor.finora.designsystem.component.list.ShelfValue
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The invisible part of a 48dp target must not be seen as a wider gap or a taller row. */
class TouchTargetGapsTest {
    @get:Rule
    val rule = createComposeRule()

    private var taps = 0

    private fun show(content: @Composable () -> Unit) = rule.setContent { PreviewTheme(dark = false) { Column(Modifier.width(300.dp)) { content() } } }

    private fun bounds(tag: String) = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
    private fun textBounds(text: String) = rule.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()

    @Composable
    private fun Row(tag: String, trailing: @Composable () -> Unit) =
        ListRow(icon = {}, title = "Denys", subtitle = "PLN", trailing = trailing, modifier = Modifier.testTag(tag), onClick = {})

    @Test
    fun aControlDoesNotMakeAListRowTaller() {
        show {
            Row("plain") {}
            Row("icon") { RoundIconButton(AppIcons.Expand, "Expand", {}) }
            Row("amount") { AmountPill("90.00", selected = false, onClick = {}) }
            Row("pill") { FilterPill("PLN", active = false, onClick = {}) }
        }
        listOf("plain", "icon", "amount", "pill").forEach { assertEquals(it, 64f, bounds(it).height.value, 0.5f) }
    }

    @Test
    fun aRowStillGrowsWithWhatIsSeen() {
        show {
            Row("tall") { Column { repeat(3) { Text("24 dp of text") } } }
        }
        assertEquals(true, bounds("tall").height > 72.dp)
    }

    @Test
    fun aControlDoesNotMakeAFormRowTaller() {
        show {
            Column(Modifier.testTag("plain")) { ShelfRow(icon = {}, label = "From", onClick = {}, trailing = { ShelfValue("Card") }) }
            Column(Modifier.testTag("swap")) {
                ShelfRow(icon = {}, label = "To", onClick = {}, trailing = { ShelfValue("Cash"); RoundIconButton(AppIcons.SwapVertical, "Swap", {}) })
            }
            Column(Modifier.testTag("clear")) {
                ShelfRow(icon = {}, label = "Ends", onClick = {}, trailing = { ShelfValue("1 Jan"); SmallPill("Clear", {}) })
            }
        }
        listOf("plain", "swap", "clear").forEach { assertEquals(it, 60f, bounds(it).height.value, 1f) }
    }

    @Test
    fun aControlDoesNotMakeATextFieldRowTaller() {
        @Composable
        fun Field(tag: String, trailing: (@Composable () -> Unit)?) =
            FormTextRow(icon = { Box(Modifier.size(36.dp)) }, label = null, value = "0", onValueChange = {}, hint = "", modifier = Modifier.testTag(tag), trailing = trailing)
        show {
            Field("plain") { Text("$") }
            Field("sign") { SmallPill("+", {}) }
        }
        assertEquals(bounds("plain").height.value, bounds("sign").height.value, 1f)
    }

    @Test
    fun pillsStandAsFarAsTheyLook() {
        show {
            Text("Type")
            PillFlow(Modifier.testTag("flow")) { FilterPill("Expenses", active = true, onClick = { taps++ }) }
            Text("Period", Modifier.fillMaxWidth())
        }
        assertEquals(32f, bounds("flow").height.value, 0.5f)
        // The target is whole: it reaches over the text above and under it.
        rule.onNodeWithText("Expenses").assertHeightIsAtLeast(48.dp).performTouchInput {
            click(Offset(centerX, bottom - 1.dp.toPx()))
        }
        rule.runOnIdle { assertEquals(1, taps) }
    }

    @Test
    fun linesOfPillsAreSixteenApart() {
        show {
            PillFlow(Modifier.testTag("flow")) { repeat(8) { FilterPill("Expenses $it", active = false, onClick = {}) } }
        }
        val lines = (0 until 8).map { textBounds("Expenses $it").top }.distinct().size
        assertEquals(32f * lines + 16f * (lines - 1), bounds("flow").height.value, 1f)
    }

    @Test
    fun chipsOfAFilterRowLeaveTheRowsPadding() {
        show {
            ChipsRow(AppIcons.Tag, "Tags", "Any", listOf(RowChip("trip", "Remove", {})), onClick = {}, modifier = Modifier.testTag("chips"))
        }
        // Padding, title, gap, chip, padding.
        assertEquals(12f + textBounds("Tags").height.value + 8f + 32f + 12f, bounds("chips").height.value, 1f)
    }

    @Test
    fun aHandleDoesNotMoveATitle() {
        show {
            SectionHeader("Debts", Modifier.testTag("plain"))
            SectionHeader("Debts", Modifier.testTag("handle"), trailing = { ReorderHandle() })
        }
        assertEquals(bounds("plain").height.value, bounds("handle").height.value, 0.5f)
    }

    @Test
    fun pillsCanAllGoAway() {
        var some by mutableStateOf(true)
        show { PillFlow(Modifier.testTag("pills")) { if (some) FilterPill("Holiday", active = false, onClick = {}) } }
        rule.runOnIdle { some = false }
        assertEquals(0f, bounds("pills").height.value, 0.5f)
    }
}
