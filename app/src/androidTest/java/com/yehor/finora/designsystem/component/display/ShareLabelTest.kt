package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.badgeContainer
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.StyleId
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Where the first style tints, the second one leaves the colour to the icon. */
class ShareLabelTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun aShareOfTheFirstStyleHasItsColour() = assertTrue(shareIsColoured(StyleId.FINORA))

    @Test
    fun aShareOfTheSecondStyleIsGrey() = assertFalse(shareIsColoured(StyleId.NOTHING))

    @Test
    fun theCircleOfTheSecondStyleIsGrey() {
        rule.setContent {
            PreviewTheme(dark = true, style = StyleId.NOTHING) {
                RoundIcon(AppIcons.Transfer, Color.Green, Modifier.testTag(TAG), container = badgeContainer(Color.Green, FinoraAlpha.SOFT))
            }
        }
        val pixels = rule.onNodeWithTag(TAG).captureToImage().toPixelMap()
        assertFalse(isColoured(pixels[pixels.width / 2, 2]))
    }

    /** Red letters are hard to read on the folds of a page, so only a mark before them is red. */
    @Test
    fun anErrorOfTheSecondStyleIsWrittenInTheColourOfText() {
        rule.setContent {
            PreviewTheme(dark = true, style = StyleId.NOTHING) { Box(Modifier.testTag(TAG)) { ErrorNote("Enter an amount", MaterialTheme.typography.bodySmall) } }
        }
        rule.onNodeWithText("Enter an amount").assertIsDisplayed()
        val pixels = rule.onNodeWithTag(TAG).captureToImage().toPixelMap()
        val coloured = (0 until pixels.width).filter { x -> (0 until pixels.height).any { y -> isColoured(pixels[x, y]) } }
        assertTrue("$coloured", coloured.isNotEmpty() && coloured.last() < pixels.width / 5)
    }

    private fun shareIsColoured(style: StyleId): Boolean {
        rule.setContent { PreviewTheme(dark = true, style = style) { Box(Modifier.testTag(TAG)) { ShareLabel("29%", Color.Green) } } }
        val pixels = rule.onNodeWithTag(TAG).captureToImage().toPixelMap()
        return (0 until pixels.width).any { x -> (0 until pixels.height).any { y -> isColoured(pixels[x, y]) } }
    }

    /** The greys of the style are a little warm. */
    private fun isColoured(color: Color): Boolean = maxOf(color.red, color.green, color.blue) - minOf(color.red, color.green, color.blue) > 0.06f

    private companion object {
        const val TAG = "label"
    }
}
