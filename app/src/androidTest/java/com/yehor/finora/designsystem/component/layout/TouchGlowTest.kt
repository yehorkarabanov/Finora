package com.yehor.finora.designsystem.component.layout

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.StyleId
import com.yehor.finora.designsystem.withAnimations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The light under the finger only watches: whatever is touched gets the touch as if there were no light. */
class TouchGlowTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun aButtonGetsItsClickAndItsLongPress() {
        var clicks = 0
        var longPresses = 0
        show { Box(Modifier.fillMaxSize().combinedClickable(onLongClick = { longPresses++ }) { clicks++ }) }
        area().performTouchInput { click() }
        area().performTouchInput { longClick() }
        rule.runOnIdle {
            assertEquals(1, clicks)
            assertEquals(1, longPresses)
        }
    }

    @Test
    fun aListScrolls() {
        val list = LazyListState()
        show { LazyColumn(Modifier.fillMaxSize(), state = list) { items(60) { Box(Modifier.height(60.dp)) } } }
        area().performTouchInput { swipeUp() }
        rule.runOnIdle { assertTrue(list.canScrollBackward) }
    }

    @Test
    fun aPagerTurns() {
        val pager = PagerState { 3 }
        show { HorizontalPager(pager, Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize()) } }
        area().performTouchInput { swipeLeft() }
        rule.runOnIdle { assertEquals(1, pager.currentPage) }
    }

    @Test
    fun theLightIsUnderTheFinger() = withAnimations(on = true) {
        show {}
        assertNotEquals(pixels(), pressed())
    }

    @Test
    fun withoutItAPressChangesNothing() = withAnimations(on = true) {
        show(enabled = false) {}
        assertEquals(pixels(), pressed())
    }

    @Test
    fun withReducedMotionAPressChangesNothing() = withAnimations(on = false) {
        show {}
        assertEquals(pixels(), pressed())
    }

    /** Its light is never on, so there is nothing to put out. */
    @Test
    fun theFirstLookRunsNoAnimationAtTheStart() = withAnimations(on = true) {
        rule.setContent { PreviewTheme(dark = true) { TouchGlowArea(enabled = true) { Box(Modifier.fillMaxSize()) } } }
        rule.waitForIdle()
        assertTrue("${rule.mainClock.currentTime}", rule.mainClock.currentTime < 1_000)
    }

    @Test
    fun nothingIsComposedWhileTheFingerMoves() {
        var compositions = 0
        show {
            compositions++
            Box(Modifier.fillMaxSize())
        }
        val before = rule.runOnIdle { compositions }
        area().performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(4f, 6f)) }
            up()
        }
        rule.runOnIdle { assertEquals(before, compositions) }
    }

    /** With the finger down, once the light has settled. */
    private fun pressed(): List<Int> {
        area().performTouchInput { down(center) }
        val seen = pixels()
        area().performTouchInput { up() }
        return seen
    }

    private fun area() = rule.onNodeWithTag(AREA)

    /** A coarse picture of the area. */
    private fun pixels(): List<Int> {
        rule.waitForIdle()
        val map = area().captureToImage().toPixelMap()
        return (0 until map.height step 20).flatMap { y -> (0 until map.width step 20).map { x -> map[x, y].value.hashCode() } }
    }

    private fun show(enabled: Boolean = true, content: @Composable () -> Unit) = rule.setContent {
        PreviewTheme(dark = true, style = StyleId.NOTHING) {
            TouchGlowArea(enabled) {
                Page(Modifier.testTag(AREA).fillMaxSize(), content)
            }
        }
    }

    private companion object {
        const val AREA = "area"
    }
}
