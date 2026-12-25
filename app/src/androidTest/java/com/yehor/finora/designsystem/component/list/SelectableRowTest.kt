package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SelectableRowTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun enabledTapCallsOnClick() {
        var n = 0
        rule.setContent { PreviewTheme(dark = false) { SelectableRow("Food", false, { n++ }) } }
        rule.onNodeWithText("Food").performClick()
        assertEquals(1, n)
    }

    @Test
    fun moreLinesStandRightUnderTheSubtitle() {
        rule.setContent {
            PreviewTheme(dark = false) {
                SelectableRow(
                    "Parents", true, {}, icon = { Box(Modifier.size(36.dp)) }, subtitle = "the rest",
                    value = { Box(Modifier.size(48.dp)) }, below = { Text("5500 left") },
                )
            }
        }
        fun bounds(text: String) = rule.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()
        // What the 48dp target of the value leaves under the text, and nothing more.
        assertEquals(4f, (bounds("5500 left").top - bounds("the rest").bottom).value, 1f)
        assertEquals(bounds("the rest").left.value, bounds("5500 left").left.value, 0.5f)
    }

    @Test
    fun disabledTapShowsTheReasonAndKeepsTheValue() {
        var n = 0
        rule.setContent {
            PreviewTheme(dark = false) {
                SelectableRow(
                    "By amount",
                    false,
                    { n++ },
                    control = RowControl.Radio,
                    enabled = false,
                    disabledReason = "Needs one currency",
                )
            }
        }
        rule.onNodeWithText("By amount").performClick()
        rule.onNodeWithText("Needs one currency").assertIsDisplayed()
        assertEquals(0, n)
    }

    @Test
    fun secondTapKeepsTheReason() {
        var n = 0
        rule.setContent {
            PreviewTheme(dark = false) {
                SelectableRow(
                    "By amount",
                    false,
                    { n++ },
                    control = RowControl.Radio,
                    enabled = false,
                    disabledReason = "Needs one currency",
                )
            }
        }
        rule.onNodeWithText("By amount").performClick()
        rule.onNodeWithText("By amount").performClick()
        rule.onNodeWithText("Needs one currency").assertIsDisplayed()
        assertEquals(0, n)
    }

    @Test
    fun lockedRowReportsSelectedAndTheReason() {
        var n = 0
        rule.setContent {
            PreviewTheme(dark = false) {
                SelectableRow("Cash", true, { n++ }, locked = true, disabledReason = "Used by an account")
            }
        }
        val row = rule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Used by an account"),
        )
        row.assertIsSelected()
        row.performClick()
        assertEquals(0, n)
    }

    @Test
    fun radioRowHasRadioButtonRole() {
        rule.setContent {
            PreviewTheme(dark = false) { SelectableRow("Weekly", true, {}, control = RowControl.Radio) }
        }
        rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .assertIsDisplayed()
    }

    @Test
    fun titleStartsAtTheRowPaddingWhenThereIsNoLeadingSlot() {
        rule.setContent { PreviewTheme(dark = false) { SelectableRow("Food", false, {}) } }
        rule.onNodeWithText("Food", useUnmergedTree = true).assertLeftPositionInRootIsEqualTo(ListRowInset)
    }
}
