package com.yehor.finora.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.display.labelDot
import com.yehor.finora.designsystem.theme.OverlineStyle
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.model.StyleId
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class LabelDotTest {
    @get:Rule
    val rule = createComposeRule()

    /** The middle of what is drawn in a colour, in px. */
    private fun middles(): Pair<Float, Float> {
        val pixels = rule.onNodeWithTag("text").captureToImage().toPixelMap()
        fun middle(weight: (Color) -> Float): Float {
            val rows = (0 until pixels.height).filter { y -> (0 until pixels.width).any { x -> weight(pixels[x, y]) > 0.5f } }
            return (rows.first() + rows.last()) / 2f
        }
        return middle { it.red - it.blue } to middle { it.blue }
    }

    @Test
    fun theDotIsAtTheMiddleOfTheCapitals() {
        var style by mutableStateOf(StyleId.NOTHING)
        var overline by mutableStateOf(true)
        rule.setContent {
            PreviewTheme(dark = true, style = style) {
                val text = if (overline) OverlineStyle else MaterialTheme.typography.bodySmall
                Box(Modifier.testTag("text").background(Color.Black).padding(4.dp)) {
                    Text("HHH", Modifier.labelDot(Color.Red, text), color = Color.White, style = text)
                }
            }
        }
        for (id in StyleId.entries) for (kind in listOf(true, false)) {
            rule.runOnIdle {
                style = id
                overline = kind
            }
            val (dot, letters) = middles()
            assertEquals("$id, overline $kind", letters, dot, 1f)
        }
    }
}
