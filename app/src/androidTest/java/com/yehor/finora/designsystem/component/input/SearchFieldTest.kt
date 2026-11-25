package com.yehor.finora.designsystem.component.input

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SearchFieldTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val clearLabel get() = context.getString(R.string.search_clear)

    @Test
    fun clearShowsOnlyWithTextAndEmptiesTheQuery() {
        var query = ""
        rule.setContent {
            PreviewTheme(dark = false) {
                var q by remember { mutableStateOf("") }
                query = q
                SearchField(q, { q = it }, "Search")
            }
        }
        rule.onNodeWithContentDescription(clearLabel).assertDoesNotExist()
        rule.onNode(hasSetTextAction()).performTextInput("tea")
        rule.onNodeWithContentDescription(clearLabel).assertIsDisplayed()
        assertEquals("tea", query)
        rule.onNodeWithContentDescription(clearLabel).performClick()
        rule.waitForIdle()
        assertEquals("", query)
        rule.onNodeWithContentDescription(clearLabel).assertDoesNotExist()
    }

    @Test
    fun imeSearchCallsOnSearch() {
        var called = 0
        rule.setContent {
            PreviewTheme(dark = false) {
                var q by remember { mutableStateOf("tea") }
                SearchField(q, { q = it }, "Search", onSearch = { called++ })
            }
        }
        rule.onNode(hasSetTextAction()).performImeAction()
        assertEquals(1, called)
    }

    @Test
    fun longQueryKeepsOneLine() {
        rule.setContent {
            PreviewTheme(dark = false) {
                var q by remember { mutableStateOf("") }
                SearchField(q, { q = it }, "Search")
            }
        }
        val empty = rule.onNode(hasSetTextAction()).getUnclippedBoundsInRoot().height
        rule.onNode(hasSetTextAction()).performTextInput("x".repeat(200))
        rule.onNode(hasSetTextAction()).assertHeightIsEqualTo(empty)
    }
}
