package com.yehor.finora.designsystem.component.input

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FilterPillTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun pillHasA48dpTouchTarget() {
        rule.setContent { PreviewTheme(dark = false) { FilterPill("Food", active = false, onClick = {}) } }
        rule.onNodeWithText("Food").assertTouchHeightIsEqualTo(48.dp)
    }

    @Test
    fun clearIsASeparateTarget() {
        var clicks = 0
        var clears = 0
        rule.setContent {
            PreviewTheme(dark = false) {
                FilterPill("Food", active = true, onClick = { clicks++ }, onClear = { clears++ })
            }
        }
        rule.onNodeWithContentDescription(context.getString(R.string.filter_clear)).performClick()
        assertEquals(0, clicks)
        assertEquals(1, clears)
    }

    @Test
    fun trailingIconShows() {
        rule.setContent {
            PreviewTheme(dark = false) { FilterPill("Accounts", active = false, onClick = {}, trailingIcon = AppIcons.Dropdown) }
        }
        rule.onNodeWithText("Accounts").assertIsDisplayed()
    }

    @Test
    fun activePillIsSelected() {
        rule.setContent {
            PreviewTheme(dark = false) {
                FilterPill("On", active = true, onClick = {})
                FilterPill("Off", active = false, onClick = {})
            }
        }
        rule.onNodeWithText("On").assertIsSelected()
        rule.onNodeWithText("Off").assertIsNotSelected()
    }

    @Test
    fun filterPillClickLabelIsAnnounced() {
        rule.setContent {
            PreviewTheme(dark = false) { FilterPill("November", active = false, onClick = {}, onClickLabel = "Change period") }
        }
        val action = rule.onNodeWithText("November").fetchSemanticsNode().config[SemanticsActions.OnClick]
        assertEquals("Change period", action.label)
    }
}
