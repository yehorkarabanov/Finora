package com.yehor.finora.designsystem.chart

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.layout.TouchGlowArea
import com.yehor.finora.designsystem.nothing.chart.board
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.withAnimations
import com.yehor.finora.domain.model.StyleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The board answers to the fingers as the wave does. */
class DotBoardTest {

    @get:Rule
    val rule = createComposeRule()

    private var selected by mutableStateOf<Int?>(null)
    private val picks = mutableListOf<Int?>()
    private var panned = 0f
    private val scroll = ScrollState(0)

    @Test
    fun aTapPicksTheNearestDayAndASecondOneClearsIt() {
        show(List(31) { 100L + it })
        rule.onNodeWithTag(CHART).performTouchInput { click(Offset(width * 10 / 30f + 2f, height / 2f)) }
        rule.runOnIdle { assertEquals(10, selected) }
        rule.onNodeWithText("Day 10", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag(CHART).performTouchInput { click(Offset(width * 10 / 30f + 2f, height / 2f)) }
        rule.runOnIdle { assertNull(selected) }
    }

    /** The days after today have no value: a tap there picks today. */
    @Test
    fun aTapAfterTodayPicksToday() {
        show(List(31) { if (it <= 12) 100L + it else null })
        rule.onNodeWithTag(CHART).performTouchInput { click(Offset(width * 0.9f, height / 2f)) }
        rule.runOnIdle { assertEquals(12, selected) }
    }

    @Test
    fun aHeldFingerPassesEveryDayOfAQuarter() {
        show(List(90) { 100L + it })
        rule.onNodeWithTag(CHART).performTouchInput {
            down(Offset(1f, height / 2f))
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            for (x in 1..width) moveTo(Offset(x.toFloat(), height / 2f))
            up()
        }
        rule.runOnIdle { assertEquals((0..89).toList(), picks.distinct()) }
    }

    @Test
    fun aSidewaysDragPansAndAnUprightOneScrolls() {
        show(List(31) { 100L + it }, gestures = WaveGestures(onPan = { panned += it }, onZoom = { _, _ -> }, onGestureEnd = {}))
        rule.onNodeWithTag(CHART).performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(-10f, 0f)) }
            up()
        }
        rule.runOnIdle {
            assertTrue("$panned", panned > 0f)
            assertEquals(0, scroll.value)
        }
        val before = panned
        rule.onNodeWithTag(CHART).performTouchInput { swipeUp() }
        rule.runOnIdle {
            assertTrue(scroll.value > 0)
            assertEquals(before, panned)
        }
    }

    @Test
    fun aScreenReaderHearsTheSameInBothStyles() {
        for (style in StyleId.entries) styles += style
        rule.setContent {
            Column {
                styles.forEach { style ->
                    PreviewTheme(dark = false, style = style) {
                        WaveChart(
                            listOf(1L, 5L, 3L),
                            Modifier.requiredSize(300.dp, 98.dp).testTag(style.name).semantics(mergeDescendants = true) { contentDescription = "From 1 to 3" },
                            selectedIndex = 1,
                            label = { "Day $it" },
                        )
                    }
                }
            }
        }
        styles.forEach { style ->
            rule.onNodeWithTag(style.name).assertContentDescriptionEquals("From 1 to 3")
            rule.onNodeWithTag(style.name).fetchSemanticsNode().config.let { assertTrue("$style $it", "Day 1" in it.toString()) }
        }
    }

    @Test
    fun nothingToShowIsAnEmptyBoard() {
        var values by mutableStateOf<List<Long?>>(emptyList())
        rule.setContent { Chart({ values }) }
        for (none in listOf(emptyList(), listOf<Long?>(null, null))) {
            values = none
            rule.waitForIdle()
            rule.onNodeWithTag(CHART).performTouchInput { click(center) }
            rule.runOnIdle { assertNull(selected) }
            assertEquals(0, colouredPixels())
        }
        values = listOf(10L, 20L)
        rule.waitForIdle()
        assertTrue(colouredPixels() > 0)
    }

    /** The touch that ends the lighting up is a tap on the chart as well. */
    @Test
    fun aTapWhileItLightsUpPicksADayAndEndsIt() = withAnimations(on = true) {
        rule.mainClock.autoAdvance = false
        rule.setContent { TouchedPage { Chart({ List(31) { 100L + it } }) } }
        repeat(4) { rule.mainClock.advanceTimeByFrame() }
        val early = colouredPixels()
        rule.onNodeWithTag(CHART).performTouchInput { down(Offset(1f, height - 4f)) }
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        assertTrue("$early ${colouredPixels()}", colouredPixels() > early * 2)
        rule.onNodeWithTag(CHART).performTouchInput { up() }
        rule.mainClock.advanceTimeBy(500)
        rule.runOnIdle { assertEquals(0, selected) }
    }

    @Composable
    private fun TouchedPage(content: @Composable () -> Unit) =
        PreviewTheme(dark = false, style = StyleId.NOTHING) { TouchGlowArea(enabled = true, content) }

    private val styles = mutableListOf<StyleId>()

    private fun show(values: List<Long?>, gestures: WaveGestures? = null) {
        rule.setContent { Chart({ values }, gestures) }
        rule.waitForIdle()
    }

    @Composable
    private fun Chart(values: () -> List<Long?>, gestures: WaveGestures? = null) = PreviewTheme(dark = false, style = StyleId.NOTHING) {
        Column(Modifier.requiredSize(300.dp, 200.dp).verticalScroll(scroll)) {
            Box(Modifier.background(Color.White)) {
                WaveChart(
                    values(),
                    Modifier.requiredSize(300.dp, 98.dp).testTag(CHART),
                    selectedIndex = selected,
                    onSelect = {
                        picks += it
                        selected = it
                    },
                    label = { "Day $it" },
                    gestures = gestures,
                )
            }
            Box(Modifier.height(600.dp))
        }
    }

    /** Dots of the values are green or red; the board itself has no colour. */
    private fun colouredPixels(): Int {
        val map = rule.onNodeWithTag(CHART).captureToImage().toPixelMap()
        return (0 until map.width).sumOf { x -> (0 until map.height).count { y -> map[x, y].let { maxOf(it.red, it.green, it.blue) - minOf(it.red, it.green, it.blue) > 0.1f } } }
    }

    private companion object {
        const val CHART = "chart"
    }
}
