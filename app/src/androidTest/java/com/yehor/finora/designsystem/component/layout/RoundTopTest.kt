package com.yehor.finora.designsystem.component.layout

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.list.ListSlice
import com.yehor.finora.designsystem.component.list.SliceHeader
import com.yehor.finora.designsystem.component.list.cardSurface
import com.yehor.finora.designsystem.component.list.sliceShape
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.pageMargin
import com.yehor.finora.domain.model.StyleId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test

class RoundTopTest {
    @get:Rule
    val rule = createComposeRule()

    private val scroll = ScrollState(0)

    /** Two cards side by side, 60dp high, and a card of the whole width under them, in a list of 100dp under 20dp of a title. */
    private fun show(style: StyleId) = rule.setContent {
        PreviewTheme(dark = false, style) {
            Column(Modifier.requiredSize(200.dp, 120.dp).background(Color.Blue)) {
                RoundTop(Modifier.padding(top = 20.dp).testTag("list")) {
                    Column(Modifier.verticalScroll(scroll)) {
                        Row(Modifier.padding(horizontal = pageMargin), Arrangement.spacedBy(8.dp)) {
                            repeat(2) { Box(Modifier.weight(1f).height(60.dp).cardSurface(sliceShape(24.dp, 24.dp), Color.Red, whole = false)) }
                        }
                        Box(Modifier.padding(horizontal = pageMargin).fillMaxWidth().height(80.dp).cardSurface(sliceShape(0.dp, 0.dp), Color.Red, whole = false))
                        Box(Modifier.height(400.dp))
                    }
                }
            }
        }
    }

    private fun scrolledBy(dp: Int): PixelMap {
        rule.runOnIdle { runBlocking { scroll.scrollTo(with(rule.density) { dp.dp.roundToPx() }) } }
        // The picture is of what has been drawn: the frame of the scroll has to be there first.
        rule.waitForIdle()
        return rule.onNodeWithTag("list").captureToImage().toPixelMap()
    }

    /** At the outer corners the page is seen, and at [inner], beside the gap between the cards, a card. */
    private fun PixelMap.assertRoundTop(inner: Boolean) {
        val side = with(rule.density) { FinoraSpacing.lg.roundToPx() }
        assertEquals("left", Color.Blue, this[side + 1, 1])
        assertEquals("right", Color.Blue, this[width - side - 2, 1])
        if (inner) {
            val gap = with(rule.density) { 4.dp.roundToPx() }
            assertEquals("left of the gap", Color.Red, this[width / 2 - gap - 2, 1])
            assertEquals("right of the gap", Color.Red, this[width / 2 + gap + 1, 1])
        }
    }

    @Test
    fun theListIsRoundAsAWhole() {
        show(StyleId.NOTHING)
        scrolledBy(0).assertRoundTop(inner = false)
        // Two cards go out: round at the sides of the screen, straight where they face each other.
        scrolledBy(28).assertRoundTop(inner = true)
        // A card without corners of its own.
        scrolledBy(75).assertRoundTop(inner = true)
        // And back.
        scrolledBy(26).assertRoundTop(inner = true)
    }

    /** Between the corners of a header and the row that has only begun to go behind it the page is never seen. */
    @Test
    fun theRowsFillTheCornersOfTheirHeader() {
        var behind by mutableStateOf(0.dp)
        rule.setContent {
            PreviewTheme(dark = false, StyleId.NOTHING) {
                BlurScope {
                    Box(Modifier.requiredSize(200.dp, 160.dp).background(Color.Blue).testTag("list")) {
                        ListSlice(1, 2, Modifier.fillMaxWidth().offset(y = 60.dp - behind)) { Box(Modifier.height(80.dp)) }
                        SliceHeader(behind) { Box(Modifier.fillMaxWidth().height(60.dp)) }
                    }
                }
            }
        }
        for (dp in listOf(0, 1, 2, 4, 8, 12, 16, 20, 24, 40)) {
            rule.runOnIdle { behind = dp.dp }
            rule.waitForIdle()
            val map = rule.onNodeWithTag("list").captureToImage().toPixelMap()
            val bottom = with(rule.density) { 60.dp.roundToPx() }
            for (y in bottom - with(rule.density) { 24.dp.roundToPx() }..bottom + 2) for (x in listOf(0, 1, map.width - 2, map.width - 1)) {
                assertNotEquals("$dp dp behind, at $x, $y", Color.Blue, map[x, y])
            }
        }
    }

    @Test
    fun anOutlinedCardIsCutStraight() {
        show(StyleId.FINORA)
        val side = with(rule.density) { FinoraSpacing.xl.roundToPx() }
        assertNotEquals(Color.Blue, scrolledBy(30)[side + 2, 1])
    }
}
