package com.yehor.finora.ui.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * [tabSwipe] on a host holding a scrolling [LazyRow], a child that consumes horizontal drags, a
 * clickable row, a vertical list, and an empty area. Swipes the children don't consume reach the callbacks.
 */
@RunWith(AndroidJUnit4::class)
class TabSwipeModifierTest {

    @get:Rule
    val rule = createComposeRule()

    private var previous = 0
    private var next = 0
    private var clicks = 0
    private lateinit var columnState: LazyListState
    private var enabledState by mutableStateOf(true)

    @Before
    fun setUp() {
        rule.setContent {
            Box(
                Modifier
                    .fillMaxSize()
                    .tabSwipe(onPrevious = { previous++ }, onNext = { next++ }, enabled = enabledState),
            ) {
                Column(Modifier.fillMaxSize()) {
                    LazyRow(Modifier.fillMaxWidth().testTag("row")) {
                        items(30) { Text("Item $it", Modifier.width(80.dp)) }
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                            .testTag("consumer")
                            .pointerInput(Unit) { detectHorizontalDragGestures { c, _ -> c.consume() } },
                    )
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(80.dp)
                            .testTag("clickable")
                            .clickable { clicks++ },
                    )
                    columnState = rememberLazyListState()
                    LazyColumn(Modifier.fillMaxWidth().height(200.dp).testTag("column"), state = columnState) {
                        items(50) { Text("Line $it", Modifier.height(40.dp)) }
                    }
                    Box(Modifier.fillMaxWidth().weight(1f).testTag("empty"))
                }
            }
        }
    }

    private fun assertCounts(expectedPrevious: Int, expectedNext: Int) {
        rule.waitForIdle()
        assertEquals("previous", expectedPrevious, previous)
        assertEquals("next", expectedNext, next)
    }

    @Test
    fun `left swipe on empty area is next`() {
        rule.onNodeWithTag("empty").performTouchInput { swipeLeft() }
        assertCounts(expectedPrevious = 0, expectedNext = 1)
    }

    @Test
    fun `right swipe on empty area is previous`() {
        rule.onNodeWithTag("empty").performTouchInput { swipeRight() }
        assertCounts(expectedPrevious = 1, expectedNext = 0)
    }

    @Test
    fun `short slow drag does nothing`() {
        rule.onNodeWithTag("empty").performTouchInput {
            swipe(start = center, end = center - Offset(width * 0.1f, 0f), durationMillis = 1500)
        }
        assertCounts(expectedPrevious = 0, expectedNext = 0)
    }

    @Test
    fun `vertical swipe does nothing`() {
        rule.onNodeWithTag("empty").performTouchInput { swipeUp() }
        assertCounts(expectedPrevious = 0, expectedNext = 0)
    }

    @Test
    fun `lazy row keeps the swipe`() {
        rule.onNodeWithTag("row").performTouchInput { swipeLeft() }
        assertCounts(expectedPrevious = 0, expectedNext = 0)
    }

    @Test
    fun `consuming child keeps the swipe`() {
        rule.onNodeWithTag("consumer").performTouchInput { swipeLeft() }
        assertCounts(expectedPrevious = 0, expectedNext = 0)
    }

    @Test
    fun `more vertical than horizontal drag does nothing`() {
        rule.onNodeWithTag("empty").performTouchInput {
            swipe(start = center, end = center + Offset(-width * 0.3f, width * 0.4f))
        }
        assertCounts(expectedPrevious = 0, expectedNext = 0)
    }

    @Test
    fun `swipe on a clickable child is next and does not click`() {
        rule.onNodeWithTag("clickable").performTouchInput { swipeLeft() }
        assertCounts(expectedPrevious = 0, expectedNext = 1)
        assertEquals("clicks", 0, clicks)
    }

    @Test
    fun `tap on a clickable child clicks only`() {
        rule.onNodeWithTag("clickable").performClick()
        assertCounts(expectedPrevious = 0, expectedNext = 0)
        assertEquals("clicks", 1, clicks)
    }

    @Test
    fun `disabled does nothing`() {
        enabledState = false
        rule.waitForIdle()
        rule.onNodeWithTag("empty").performTouchInput { swipeLeft() }
        assertCounts(expectedPrevious = 0, expectedNext = 0)
    }

    @Test
    fun `second finger cancels`() {
        rule.onNodeWithTag("empty").performTouchInput {
            down(0, center)
            down(1, center + Offset(0f, height * 0.25f))
            moveBy(0, Offset(-width * 0.5f, 0f))
            up(1)
            up(0)
        }
        assertCounts(expectedPrevious = 0, expectedNext = 0)
    }

    @Test
    fun `cancelled gesture does nothing`() {
        rule.onNodeWithTag("empty").performTouchInput {
            down(center)
            moveBy(Offset(-width * 0.5f, 0f))
            cancel()
        }
        assertCounts(expectedPrevious = 0, expectedNext = 0)
    }

    @Test
    fun `small quick drift on a clickable clicks and does not switch`() {
        rule.onNodeWithTag("clickable").performTouchInput {
            swipe(start = center, end = center + Offset(12.dp.toPx(), 0f), durationMillis = 80)
        }
        assertCounts(expectedPrevious = 0, expectedNext = 0)
        assertEquals("clicks", 1, clicks)
    }

    @Test
    fun `near-vertical drag on a lazy column still scrolls`() {
        rule.onNodeWithTag("column").performTouchInput {
            swipe(start = center, end = center + Offset(-60.dp.toPx(), -45.dp.toPx()))
        }
        assertCounts(expectedPrevious = 0, expectedNext = 0)
        val scrolled = columnState.firstVisibleItemIndex > 0 || columnState.firstVisibleItemScrollOffset > 0
        assertTrue("column scrolled", scrolled)
    }
}
