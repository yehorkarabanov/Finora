package com.yehor.finora.designsystem.component.sheet

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SheetHeaderTest {

    @get:Rule
    val rule = createComposeRule()

    @Composable
    private fun Header(clear: Boolean, scale: Float) =
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
            SheetHeader(
                "Categories",
                Modifier.testTag("h"),
                trailing = if (clear) ({ TextAction("Clear", {}) }) else null,
            )
        }

    private fun heightWithAndWithoutTrailing(scale: Float): Pair<Dp, Dp> {
        val clear = mutableStateOf(false)
        rule.setContent { PreviewTheme(dark = false) { Header(clear.value, scale) } }
        val without = rule.onNodeWithTag("h").getUnclippedBoundsInRoot().height
        clear.value = true
        rule.waitForIdle()
        val with = rule.onNodeWithTag("h").getUnclippedBoundsInRoot().height
        return without to with
    }

    @Test
    fun `header height ignores trailing`() {
        val (without, with) = heightWithAndWithoutTrailing(1f)
        assertEquals(without.value, with.value, 0.01f)
        assertEquals(48f, with.value, 0.01f)
    }

    @Test
    fun `header height ignores trailing at font scale 2`() {
        val (without, with) = heightWithAndWithoutTrailing(2f)
        assertEquals(without.value, with.value, 0.01f)
        assertTrue("header grows instead of clipping: $with", with >= 48.dp)
        rule.onNodeWithText("Categories").assertIsDisplayed()
    }

    @Test
    fun `title is a heading`() {
        rule.setContent { PreviewTheme(dark = false) { Header(clear = false, scale = 1f) } }
        rule.onNodeWithText("Categories")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }
}
