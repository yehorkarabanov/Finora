package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.layout.TouchGlowArea
import com.yehor.finora.designsystem.dots.FigureMotion
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.withAnimations
import com.yehor.finora.domain.model.StyleId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** How much lighter the darkest pixel of a small dot may be in another place. */
private const val EDGE = 0.25f

/** The main number of a screen in dots: never cut, never with a hole, and read out as text. */
class MainFigureTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun aLongAmountGetsSmallerInsteadOfCut() {
        show(StyleId.NOTHING, fontScale = 2f) { Figure("12 345 678 901.25", "₴") }
        val box = pixels(BOX)
        val figure = pixels(FIGURE)
        assertTrue("${figure.width} of ${box.width}", figure.width <= box.width)
        // The crossbars of the ₴ end the figure: a cut one would run on to the edge at full height.
        val lit = litColumns(figure)
        assertTrue("$lit of ${figure.width}", lit.last() in figure.width * 9 / 10 until figure.width)
        rule.onNodeWithTag(FIGURE).assertTextEquals("12 345 678 901.25 ₴")
    }

    /** The number stays in dots; the symbol is in the text font, as tall as the small digits. */
    @Test
    fun aSymbolWithoutADrawingIsWritten() {
        for ((symbol, tag) in listOf("zł" to "a", "CHF" to "b")) expected += tag to symbol
        show(StyleId.NOTHING) {
            Column { expected.forEach { (tag, symbol) -> Figure("1234.50", symbol, tag) } }
        }
        expected.forEach { (tag, symbol) ->
            rule.onNodeWithTag(tag).assertTextEquals("1234.50 $symbol")
            assertFalse(symbol, isText(tag))
            val map = pixels(tag)
            assertTrue(symbol, litColumns(map).last() > map.width * 9 / 10)
        }
    }

    @Test
    fun aNumberWithAnUnknownCharacterIsWritten() {
        show(StyleId.NOTHING) { Figure("1’234.50", "₴") }
        assertTrue(isText(FIGURE))
        rule.onNodeWithTag(FIGURE).assertTextEquals("1’234.50 ₴")
    }

    @Test
    fun theFirstLookWritesEveryAmount() {
        show(StyleId.FINORA) {
            Column {
                Figure("1234.50", "₴")
                Box(Modifier.background(Color.White)) {
                    AmountText("1234.50", MaterialTheme.typography.displayLarge, Color.Black, Modifier.testTag("text"), animate = false, symbol = "₴")
                }
            }
        }
        assertSamePicture("text", FIGURE)
    }

    @Test
    fun lightingUpEndsWithEveryDot() = withAnimations(on = true) {
        var text by mutableStateOf("1234.50")
        show(StyleId.NOTHING) {
            Column {
                Figure(text, "₴", "lit", animate = true)
                Figure(text, "₴")
            }
        }
        for (value in listOf("1234.50", "987.65")) {
            text = value
            rule.waitForIdle()
            assertSamePicture("lit", FIGURE)
        }
    }

    /** A list gives up what is scrolled away; the total was already seen. */
    @Test
    fun aFigureThatComesBackIsLit() = withAnimations(on = true) {
        var there by mutableStateOf(true)
        show(StyleId.NOTHING) {
            val holder = rememberSaveableStateHolder()
            Column {
                Box(Modifier.testTag(BOX)) { if (there) holder.SaveableStateProvider("figure") { Figure("1234.50", "₴", "lit", animate = true) } }
                Figure("1234.50", "₴")
            }
        }
        rule.waitForIdle()
        there = false
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        there = true
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        assertSamePicture("lit", FIGURE)
    }

    /** What was typed is told at once and only the new digit is still dark; the others never go out. */
    @Test
    fun aTypedDigitLightsUpAlone() = withAnimations(on = true) {
        var text by mutableStateOf("123")
        show(StyleId.NOTHING) {
            Column {
                Box(Modifier.background(Color.White)) {
                    MainFigure(text, FigureSize.Keypad, MaterialTheme.typography.displayLarge, Color.Black, Modifier.testTag("typed"), motion = FigureMotion.Typed)
                }
                Box(Modifier.background(Color.White)) {
                    MainFigure("1234", FigureSize.Keypad, MaterialTheme.typography.displayLarge, Color.Black, Modifier.testTag(FIGURE))
                }
            }
        }
        rule.mainClock.autoAdvance = false
        text = "1234"
        rule.mainClock.advanceTimeByFrame()
        rule.onNodeWithTag("typed").assertTextEquals("1234")
        val (half, whole) = pixels("typed") to pixels(FIGURE)
        assertEquals(whole.width, half.width)
        val fourth = whole.width * 3 / 4 + 4
        assertEquals(litColumns(whole).filter { it < fourth - 8 }, litColumns(half).filter { it < fourth - 8 })
        assertTrue("${litColumns(half)}", litColumns(half).none { it > fourth })
        rule.mainClock.advanceTimeBy(200)
        assertSamePicture(FIGURE, "typed")
    }

    @Test
    fun aTouchAnywhereLightsTheWholeFigure() = withAnimations(on = true) {
        var text by mutableStateOf("1234.50")
        show(StyleId.NOTHING) {
            TouchGlowArea(enabled = true) {
                Column {
                    Figure(text, "₴", "lit", animate = true)
                    Figure("987.65", "₴")
                    Box(Modifier.testTag("elsewhere").size(40.dp))
                }
            }
        }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        text = "987.65"
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        assertNotEquals(litColumns(pixels(FIGURE)), litColumns(pixels("lit")))
        rule.onNodeWithTag("elsewhere").performTouchInput { down(center) }
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        assertSamePicture("lit", FIGURE)
    }

    /** A line of text has air of its own above the digits; dots begin at the very top. */
    @Test
    fun dotsHaveAirAroundThem() {
        var look by mutableStateOf(StyleId.NOTHING)
        rule.setContent { PreviewTheme(dark = false, style = look) { Box(Modifier.testTag(BOX).figureAir()) { Box(Modifier.size(20.dp)) } } }
        rule.onNodeWithTag(BOX).assertHeightIsEqualTo(36.dp)
        look = StyleId.FINORA
        rule.onNodeWithTag(BOX).assertHeightIsEqualTo(20.dp)
    }

    private val expected = mutableListOf<Pair<String, String>>()

    @Composable
    private fun Figure(text: String, symbol: String, tag: String = FIGURE, animate: Boolean = false) = Box(Modifier.background(Color.White)) {
        MainFigure(text, FigureSize.Hero, MaterialTheme.typography.displayLarge, Color.Black, Modifier.testTag(tag), symbol = symbol, motion = if (animate) FigureMotion.Value else FigureMotion.None)
    }

    private fun show(style: StyleId, fontScale: Float = 1f, content: @Composable () -> Unit) = rule.setContent {
        PreviewTheme(dark = false, style = style) {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                Box(Modifier.testTag(BOX).requiredWidth(320.dp)) { content() }
            }
        }
    }

    /** Only text in a font has a layout to give. */
    private fun isText(tag: String): Boolean =
        SemanticsActions.GetTextLayoutResult in rule.onNodeWithTag(tag).fetchSemanticsNode().config.also { assertTrue(SemanticsProperties.Text in it) }

    private fun assertSamePicture(expected: String, actual: String) {
        val (one, other) = pixels(expected) to pixels(actual)
        assertEquals(one.width to one.height, other.width to other.height)
        // The same dot in another place may lose or gain a pixel of its edge: that is up to the graphics of the device. So each
        // pixel is compared by the darkest one around it, and a dot that is missing or not lit yet still differs.
        for (x in 0 until one.width) for (y in 0 until one.height) {
            val (a, b) = darkest(one, x, y) to darkest(other, x, y)
            assertTrue("$x,$y: $a $b", abs(a - b) < EDGE)
        }
    }

    private fun darkest(map: PixelMap, x: Int, y: Int): Float =
        (max(x - 1, 0)..min(x + 1, map.width - 1)).minOf { i -> (max(y - 1, 0)..min(y + 1, map.height - 1)).minOf { j -> map[i, j].red } }

    private fun pixels(tag: String): PixelMap = rule.onNodeWithTag(tag).captureToImage().toPixelMap()

    /** Columns of the picture with something dark in them. */
    private fun litColumns(map: PixelMap): List<Int> = (0 until map.width).filter { x -> (0 until map.height).any { map[x, it].red < 0.5f } }

    private companion object {
        const val BOX = "box"
        const val FIGURE = "figure"
    }
}
