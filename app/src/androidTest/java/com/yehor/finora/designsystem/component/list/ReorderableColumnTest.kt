package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertTopPositionInRootIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReorderableColumnTest {

    @get:Rule
    val rule = createComposeRule()

    private val moves = mutableListOf<Pair<Int, Int>>()
    private val starts = mutableListOf<Int>()

    private lateinit var scroll: ScrollState
    private var liftFill = Color.Unspecified

    /**
     * [editOnDragStart]: like the Accounts tab, a pick-up switches `handleDrag` on mid-drag.
     * [compactOnDragStart]: rows are 80dp until a pick-up, then 56dp (normal row to compact row).
     */
    private fun setList(
        handleDrag: Boolean = true,
        moveUpLabel: String? = null,
        moveDownLabel: String? = null,
        editOnDragStart: Boolean = false,
        compactOnDragStart: Boolean = false,
        initial: List<String> = listOf("A", "B", "C"),
    ) {
        val items = mutableStateListOf(*initial.toTypedArray())
        var edit by mutableStateOf(handleDrag)
        var compact by mutableStateOf(!compactOnDragStart)
        rule.setContent {
            PreviewTheme(dark = false) {
                scroll = rememberScrollState()
                liftFill = MaterialTheme.colorScheme.surfaceContainerHigh
                Column(Modifier.verticalScroll(scroll)) {
                    ReorderableColumn(
                        items = items,
                        key = { it },
                        onMove = { from, to ->
                            moves += from to to
                            items.add(to, items.removeAt(from))
                        },
                        handleDrag = edit,
                        moveUpLabel = moveUpLabel,
                        moveDownLabel = moveDownLabel,
                        onDragStart = {
                            starts += it
                            if (editOnDragStart) edit = true
                            compact = true
                        },
                    ) { item, _, _ ->
                        Row(Modifier.fillMaxWidth().height(if (compact) 56.dp else 80.dp).testTag("row-$item")) {
                            Text(if (editOnDragStart && edit) "$item (edit)" else item, Modifier.weight(1f))
                            Box(Modifier.size(48.dp).testTag("handle-$item").dragHandle())
                        }
                    }
                    Spacer(Modifier.height(2000.dp))
                }
            }
        }
    }

    private fun SemanticsNodeInteraction.swipeDown(rows: Float, longPress: Boolean = false) =
        performTouchInput {
            down(center)
            if (longPress) advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(0f, rows * 56.dp.toPx()))
            up()
        }

    private fun SemanticsNodeInteraction.longPressDown() {
        var longPressMs = 0L
        performTouchInput {
            longPressMs = viewConfiguration.longPressTimeoutMillis
            down(center)
        }
        // No event follows the down, so the long-press timeout runs on the test clock.
        rule.mainClock.advanceTimeBy(longPressMs + 100)
        rule.waitForIdle()
    }

    /** Colour of an empty spot in the row (right of the text, left of the handle). */
    private fun rowPixel(tag: String): Color {
        val image = rule.onNodeWithTag(tag).captureToImage().toPixelMap()
        return image[image.width * 3 / 5, image.height / 2]
    }

    @Test
    fun liftedRowDrawsOnAnOpaqueFill() {
        setList()
        val before = rowPixel("row-A")
        assertNotEquals(liftFill, before)
        rule.onNodeWithTag("handle-A").performTouchInput {
            down(center)
            moveBy(Offset(0f, 0.3f * 56.dp.toPx()))
        }
        rule.waitForIdle()
        assertEquals(liftFill, rowPixel("row-A"))
        rule.onNodeWithTag("handle-A").performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(before, rowPixel("row-A"))
    }

    @Test
    fun rowsThatTurnCompactAfterPickUpDropWhereTheRowIsDrawn() {
        setList(handleDrag = false, compactOnDragStart = true)
        val row = rule.onNodeWithTag("row-A")
        row.longPressDown()
        rule.onNodeWithTag("row-A").assertHeightIsEqualTo(56.dp)
        // Live 56dp rows: centre 28 + 100 = 128dp, inside slot 2 (112..168). The 80dp heights
        // captured at pick-up would put it at 40 + 100 = 140dp, inside slot 1 (80..160).
        row.performTouchInput {
            moveBy(Offset(0f, 100.dp.toPx()))
            up()
        }
        rule.waitForIdle()
        assertEquals(listOf(0 to 2), moves)
    }

    @Test
    fun singleItemDoesNotLift() {
        setList(initial = listOf("A"))
        rule.onNodeWithTag("row-A").longPressDown()
        rule.onNodeWithTag("row-A").performTouchInput {
            moveBy(Offset(0f, 56.dp.toPx()))
            up()
        }
        rule.onNodeWithTag("handle-A").swipeDown(1f)
        rule.waitForIdle()
        assertTrue(starts.isEmpty())
        assertTrue(moves.isEmpty())
    }

    @Test
    fun handleDragMovesFirstToLast() {
        setList()
        rule.onNodeWithTag("handle-A").swipeDown(2.2f)
        rule.waitForIdle()
        assertEquals(listOf(0 to 2), moves)
    }

    @Test
    fun noMoveWhenDroppedInPlace() {
        setList()
        rule.onNodeWithTag("handle-A").swipeDown(0.3f)
        rule.waitForIdle()
        assertEquals(listOf(0), starts) // past touch slop: a drag started
        assertTrue(moves.isEmpty())
    }

    @Test
    fun dropFrameDrawsPassedRowsInTheirNewSlots() {
        setList()
        val handle = rule.onNodeWithTag("handle-A")
        handle.performTouchInput {
            down(center)
            moveBy(Offset(0f, 2.2f * 56.dp.toPx()))
        }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        handle.performTouchInput { up() }
        rule.mainClock.advanceTimeByFrame()
        assertEquals(listOf(0 to 2), moves)
        // First frame after the drop: B and C sit in slots 0 and 1, not one row above.
        rule.onNodeWithText("B").assertTopPositionInRootIsEqualTo(0.dp)
        rule.onNodeWithText("C").assertTopPositionInRootIsEqualTo(56.dp)
    }

    @Test
    fun handleDragDisabledNeedsLongPress() {
        setList(handleDrag = false)
        rule.onNodeWithTag("handle-A").swipeDown(2.2f)
        rule.waitForIdle()
        assertTrue(moves.isEmpty())
        assertTrue(starts.isEmpty())

        rule.onNodeWithTag("handle-A").swipeDown(2.2f, longPress = true)
        rule.waitForIdle()
        assertEquals(listOf(0 to 2), moves)
        assertEquals(listOf(0), starts)
    }

    @Test
    fun longPressDragSurvivesSwitchToEditModeAndDoesNotScrollTheParent() {
        setList(handleDrag = false, editOnDragStart = true)
        val row = rule.onNodeWithTag("row-A")
        row.longPressDown()
        assertEquals(listOf(0), starts)
        rule.onNodeWithText("A (edit)").assertExists()
        row.performTouchInput {
            moveBy(Offset(0f, 2.2f * 56.dp.toPx()))
            up()
        }
        rule.waitForIdle()
        assertEquals(listOf(0 to 2), moves)
        assertEquals(0, scroll.value)
    }

    @Test
    fun customActionsMoveUpAndDown() {
        setList(moveUpLabel = "Move up", moveDownLabel = "Move down")

        // The merged node a screen reader focuses (the row's text) must carry the actions itself.
        fun actions(text: String) = rule.onNodeWithText(text)
            .fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty()

        val b = actions("B")
        assertNotNull(b.find { it.label == "Move up" })
        assertNotNull(b.find { it.label == "Move down" })
        assertNotNull(actions("A").find { it.label == "Move down" })
        assertNull(actions("A").find { it.label == "Move up" })
        assertNotNull(actions("C").find { it.label == "Move up" })
        assertNull(actions("C").find { it.label == "Move down" })

        rule.runOnIdle { b.first { it.label == "Move up" }.action.invoke() }
        rule.waitForIdle()
        assertEquals(listOf(1 to 0), moves)
    }

    private lateinit var listState: LazyListState

    /** A 300dp lazy list holding one item: a column of 12 rows x 56dp (672dp), scrolled by [scrolledBy]. */
    private fun setScrollingList(scrolledBy: Dp) {
        val items = mutableStateListOf(*List(12) { "R$it" }.toTypedArray())
        rule.setContent {
            PreviewTheme(dark = false) {
                listState = rememberLazyListState()
                LazyColumn(Modifier.height(300.dp).fillMaxWidth(), state = listState) {
                    item {
                        ReorderableColumn(
                            items = items,
                            key = { it },
                            onMove = { from, to ->
                                moves += from to to
                                items.add(to, items.removeAt(from))
                            },
                            scrollState = listState,
                        ) { item, _, _ ->
                            Row(Modifier.fillMaxWidth().height(56.dp).testTag("row-$item")) {
                                Text(item, Modifier.weight(1f))
                                Box(Modifier.size(48.dp).testTag("handle-$item").dragHandle())
                            }
                        }
                    }
                }
            }
        }
        val px = with(rule.density) { scrolledBy.toPx() }
        rule.runOnIdle { listState.dispatchRawDelta(px) }
        rule.waitForIdle()
    }

    /** Keeps the finger still for [ms] on the test clock, one 16ms frame at a time. */
    private fun SemanticsNodeInteraction.hold(ms: Long) {
        repeat((ms / 16).toInt()) {
            performTouchInput { advanceEventTime(16) }
            rule.mainClock.advanceTimeBy(16)
        }
        rule.waitForIdle()
    }

    private fun scrollOffset() = rule.runOnIdle { listState.firstVisibleItemScrollOffset }

    @Test
    fun autoScrollTopEdgeReachesFirstSlot() {
        setScrollingList(scrolledBy = 1000.dp) // clamps to the end: 672 - 300 = 372dp
        assertTrue(scrollOffset() > 0)
        val handle = rule.onNodeWithTag("handle-R11")
        // The handle centre sits 268dp into the list; 250dp up puts the row's centre in the top zone.
        handle.performTouchInput {
            down(center)
            moveBy(Offset(0f, -250.dp.toPx()))
        }
        rule.waitForIdle()
        handle.hold(3_000)
        handle.performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(listOf(11 to 0), moves)
        assertEquals(0, scrollOffset())
    }

    @Test
    fun noAutoScrollOutsideZones() {
        setScrollingList(scrolledBy = 186.dp)
        val before = scrollOffset()
        // R6 spans 336..392dp of the column: 150..206dp of the list, its centre 178dp (zones end at 64 and 236).
        val handle = rule.onNodeWithTag("handle-R6")
        handle.performTouchInput {
            down(center)
            moveBy(Offset(0f, 0.3f * 56.dp.toPx()))
        }
        rule.waitForIdle()
        handle.hold(1_000)
        assertEquals(before, scrollOffset())
        handle.performTouchInput { up() }
        rule.waitForIdle()
        assertTrue(moves.isEmpty())
    }

    @Test
    fun noAutoScrollPastEnd() {
        setScrollingList(scrolledBy = 1000.dp)
        val before = scrollOffset()
        // R11's centre sits at 272dp of the 300dp list: already in the bottom zone.
        val handle = rule.onNodeWithTag("handle-R11")
        handle.performTouchInput {
            down(center)
            moveBy(Offset(0f, 0.3f * 56.dp.toPx()))
        }
        rule.waitForIdle()
        handle.hold(1_000)
        assertEquals(before, scrollOffset())
        handle.performTouchInput { up() }
        rule.waitForIdle()
        assertTrue(moves.isEmpty())
    }
}
