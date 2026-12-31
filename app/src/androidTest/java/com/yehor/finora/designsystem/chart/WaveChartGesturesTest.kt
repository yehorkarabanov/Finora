package com.yehor.finora.designsystem.chart

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** The fingers on a chart: a tap, a hold that follows the finger, a sideways drag and a pinch. */
class WaveChartGesturesTest {

    @get:Rule
    val rule = createComposeRule()

    private var selected by mutableStateOf<Int?>(null)
    private val picked = mutableListOf<Int?>()
    private var panned = 0f
    private val zooms = mutableListOf<Float>()
    private val ends = mutableListOf<Float>()

    @Before
    fun show() {
        rule.setContent {
            PreviewTheme(dark = false) {
                Box(Modifier.testTag("chart")) {
                    WaveChart(
                        values = List(11) { it * 100L },
                        modifier = Modifier.width(220.dp).height(120.dp),
                        selectedIndex = selected,
                        onSelect = {
                            picked += it
                            selected = it
                        },
                        label = { "day $it" },
                        gestures = WaveGestures(onPan = { panned += it }, onZoom = { scale, _ -> zooms += scale }, onGestureEnd = { ends += it }),
                        live = false,
                    )
                }
            }
        }
    }

    private fun touch(gesture: TouchInjectionScope.() -> Unit) {
        rule.onNodeWithTag("chart").performTouchInput(gesture)
        rule.waitForIdle()
    }

    private fun TouchInjectionScope.at(share: Float) = Offset(width * share, centerY)

    @Test
    fun aTapPicksTheNearestDayAndASecondOneClearsIt() {
        touch { click(at(0.31f)) }
        assertEquals(3, selected)
        rule.onNodeWithText("day 3").assertIsDisplayed()
        touch { click(at(0.29f)) }
        assertNull(selected)
    }

    @Test
    fun aHoldFollowsTheFinger() {
        touch {
            down(at(0.2f))
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            for (step in 3..8) moveTo(at(step / 10f))
            up()
        }
        assertEquals(8, selected)
        assertEquals((2..8).toList(), picked.distinct())
        assertEquals("a hold does not move the window", 0f, panned)
        assertTrue(ends.isEmpty())
    }

    @Test
    fun aDragMovesTheWindow() {
        touch { swipe(at(0.8f), at(0.3f), durationMillis = 200) }
        assertTrue("panned $panned towards later days", panned in 0.35f..0.5f)
        assertEquals(1, ends.size)
        assertTrue("released at ${ends.single()}", ends.single() > 0f)
        assertNull(selected)
    }

    @Test
    fun aPinchZooms() {
        touch { pinch(at(0.45f), at(0.2f), at(0.55f), at(0.8f)) }
        assertTrue("zoomed ${zooms.fold(1f, Float::times)}", zooms.fold(1f, Float::times) > 2f)
        assertEquals("a pinch ends where the fingers left it", listOf(0f), ends)
        assertNull(selected)
    }
}
