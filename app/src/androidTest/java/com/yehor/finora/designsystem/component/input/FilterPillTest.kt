package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.StyleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    /** On the page of the light look a chosen pill once had exactly the colour of the page. */
    @Test
    fun aChosenPillIsSeenOnThePage() {
        rule.setContent {
            PreviewTheme(dark = false, style = StyleId.NOTHING) {
                Box(Modifier.testTag("page").size(200.dp, 48.dp).background(MaterialTheme.colorScheme.background)) {
                    FilterPill("On", active = true, onClick = {}, modifier = Modifier.width(100.dp))
                }
            }
        }
        val map = rule.onNodeWithTag("page").captureToImage().toPixelMap()
        val pill = map[map.width / 30, map.height / 2].luminance()
        val page = map[map.width * 9 / 10, map.height / 2].luminance()
        assertTrue("$pill on $page", page - pill > 0.05f)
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
