package com.yehor.finora.designsystem.component.button

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ButtonsTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun actionsHave48dpTargetsAndFire() {
        var n = 0
        rule.setContent {
            PreviewTheme(false) {
                Column {
                    TextAction("Undo", { n++ })
                    SecondaryButton("Skip", { n++ })
                    SoftButton("Restore", { n++ }, icon = AppIcons.Resume)
                }
            }
        }
        listOf("Undo", "Skip", "Restore").forEach {
            rule.onNodeWithText(it).assertHeightIsAtLeast(48.dp).performClick()
        }
        assertEquals(3, n)
    }

    @Test
    fun disabledTextActionIgnoresTaps() {
        var n = 0
        rule.setContent { PreviewTheme(false) { TextAction("Undo", { n++ }, enabled = false) } }
        rule.onNodeWithText("Undo").assertIsNotEnabled().performClick()
        assertEquals(0, n)
    }

    @Test
    fun secondaryButtonWrapsItsLabelWithoutAWidthModifier() {
        rule.setContent { PreviewTheme(false) { Box(Modifier.width(300.dp)) { SecondaryButton("Skip", {}) } } }
        val width = rule.onNodeWithText("Skip").getUnclippedBoundsInRoot().width
        assertTrue("width $width should be < 300.dp", width < 300.dp)
    }

    @Test
    fun secondaryButtonFillsTheWidthFromModifier() {
        rule.setContent { PreviewTheme(false) { Box(Modifier.width(300.dp)) { SecondaryButton("Skip", {}, Modifier.fillMaxWidth()) } } }
        rule.onNodeWithText("Skip").assertWidthIsEqualTo(300.dp)
    }

    @Test
    fun secondaryButtonIconIsDecorative() {
        rule.setContent { PreviewTheme(false) { SecondaryButton("Back up", {}, icon = AppIcons.Export) } }
        rule.onNodeWithText("Back up")
            .assertTextEquals("Back up")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
            .assertHeightIsAtLeast(52.dp)
    }
}
