package com.yehor.finora.ui.categories

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.category.CategoryRules.ParentCheck
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.ui.common.ColorPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The form of a category has two layouts; whatever one can do, the other can. */
@RunWith(AndroidJUnit4::class)
class CategoryFormLooksTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var style by mutableStateOf(StyleId.FINORA)
    private var state by mutableStateOf(previewFormState("Cafes"))
    private val colors = mutableListOf<Long>()
    private val icons = mutableListOf<String>()
    private var parents = 0
    private var saves = 0

    private fun text(id: Int, vararg args: Any) = rule.activity.getString(id, *args)

    private fun show(modifier: Modifier = Modifier) = rule.setContent {
        PreviewTheme(dark = true, style = style) {
            Box(modifier) {
                CategoryFormContent(state, {}, { state = state.copy(name = it) }, { icons += it }, { colors += it }, { parents++ }, { saves++ })
            }
        }
    }

    private fun inBoth(check: () -> Unit) = StyleId.entries.forEach {
        rule.runOnIdle { style = it }
        rule.waitForIdle()
        check()
    }

    private fun says(what: String) = hasText(what, substring = true, ignoreCase = true) or hasContentDescription(what, substring = true)
    private fun there(what: String) = assertTrue("$style: $what", rule.onAllNodes(says(what)).fetchSemanticsNodes().isNotEmpty())

    /** On the page they are the last thing. In the other layout the large icon opens a sheet that has them. */
    private fun color(number: Int): SemanticsNodeInteraction {
        val shown = text(R.string.picker_color_item, number)
        if (style == StyleId.NOTHING) {
            rule.onNodeWithContentDescription(text(R.string.picker_icon) + ", " + text(R.string.picker_color)).performClick()
            rule.onNodeWithText(text(R.string.picker_color)).performClick()
            return rule.onNodeWithContentDescription(shown).performScrollTo()
        }
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 10_000f) }
        rule.waitForIdle()
        return rule.onNodeWithContentDescription(shown).performScrollTo()
    }

    @Test
    fun everythingTheFormCanDoIsThere() {
        show()
        inBoth {
            rule.onNode(hasSetTextAction() and hasText("Cafes")).assertExists()
            listOf(R.string.transaction_kind_expense, R.string.category_form_parent_title, R.string.picker_icon, R.string.picker_color).forEach { there(text(it)) }
            there("Food")
            rule.onNode(says(text(R.string.category_form_parent_title))).performScrollTo().performClick()
            rule.onNodeWithText(text(R.string.category_cta_create)).performClick()
        }
        assertEquals(StyleId.entries.size to StyleId.entries.size, parents to saves)
    }

    @Test
    fun theColourIsTheOneThatWasTapped() {
        show()
        inBoth { color(3).performClick() }
        assertEquals(List(StyleId.entries.size) { ColorPalette.colors[2] }, colors)
    }

    @Test
    fun theChosenColourIsInView() {
        state = state.copy(color = ColorPalette.colors[25])
        show()
        inBoth {
            val chosen = color(26)
            chosen.assertIsDisplayed()
            chosen.assertIsSelected()
        }
    }

    @Test
    fun theIconIsChosenInTheSheetOfTheLargeOne() {
        style = StyleId.NOTHING
        show()
        rule.onNodeWithContentDescription(text(R.string.picker_icon) + ", " + text(R.string.picker_color)).performClick()
        val label = text(R.string.picker_icon_item, text(IconCatalog.label("bus")))
        rule.onNode(hasSetTextAction() and hasText(text(R.string.picker_icon_search))).performTextInput(text(IconCatalog.label("bus")))
        rule.onNodeWithContentDescription(label).performClick()
        assertEquals(listOf("bus"), icons)
    }

    @Test
    fun aWrongParentIsExplained() {
        state = state.copy(parentRejected = ParentCheck.CYCLE)
        show()
        inBoth { rule.onNode(says(text(R.string.category_form_error_cycle))).performScrollTo().assertIsDisplayed() }
    }

    @Test
    fun aLongNameIsExplained() {
        state = previewFormState("x".repeat(55))
        show()
        inBoth { rule.onNode(says(text(R.string.category_form_error_name_long))).performScrollTo().assertIsDisplayed() }
    }

    /** What is left of a phone under a keyboard. */
    @Test
    fun theNameStaysAboveTheKeyboard() {
        style = StyleId.NOTHING
        show(Modifier.requiredSize(360.dp, 330.dp))
        val name = rule.onNode(hasSetTextAction() and hasText("Cafes"))
        name.performSemanticsAction(SemanticsActions.RequestFocus)
        rule.waitForIdle()
        val button = rule.onNodeWithText(text(R.string.category_cta_create)).getUnclippedBoundsInRoot()
        name.assertIsDisplayed()
        assertTrue("the name ends above the button", name.getUnclippedBoundsInRoot().bottom <= button.top)
    }
}
