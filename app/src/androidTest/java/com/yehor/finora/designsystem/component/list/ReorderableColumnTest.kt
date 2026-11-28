package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertTopPositionInRootIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
     * [overscroll] false: the parent scroll has no overscroll effect (see [handleDragDisabledNeedsLongPress]).
     */
    private fun setList(
        handleDrag: Boolean = true,
        moveUpLabel: String? = null,
        moveDownLabel: String? = null,
        editOnDragStart: Boolean = false,
        compactOnDragStart: Boolean = false,
        initial: List<String> = listOf("A", "B", "C"),
        overscroll: Boolean = true,
    ) {
        val items = mutableStateListOf(*initial.toTypedArray())
        var edit by mutableStateOf(handleDrag)
        var compact by mutableStateOf(!compactOnDragStart)
        rule.setContent {
            PreviewTheme(dark = false) {
                scroll = rememberScrollState()
                liftFill = MaterialTheme.colorScheme.surfaceContainerHigh
                Column(
                    if (overscroll) Modifier.verticalScroll(scroll) else Modifier.verticalScroll(scroll, overscrollEffect = null),
                ) {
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
        // The first swipe is not a reorder, so the parent scroll takes it and, at the top, stretches
        // (overscroll). The stretch runs on the platform's real-time clock, so whether it has settled
        // when the second gesture lands depends on device speed: still active, the scroll claims the
        // second gesture (the row lifts, then drops in place) or keeps the test from ever idling.
        setList(handleDrag = false, overscroll = false)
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

    // --- Nested columns: P1 { P1a, P1b }, P2 { P2a, P2b }, every row 56dp, both levels ReorderDragArea.Row.

    private val outerMoves = mutableListOf<Pair<Int, Int>>()
    private val outerStarts = mutableListOf<Int>()
    private val innerMoves = mapOf("P1" to mutableListOf<Pair<Int, Int>>(), "P2" to mutableListOf())
    private val innerStarts = mapOf("P1" to mutableListOf<Int>(), "P2" to mutableListOf())

    /**
     * [hosted]: inside a 300dp `LazyColumn` after a 600dp spacer item, its state passed to both levels.
     * [rowFill]: P2 and its children paint this opaque fill (real rows have none; it shows draw order).
     */
    private fun setNested(labels: Boolean = false, hosted: Boolean = false, rowFill: Color? = null) {
        val parents = mutableStateListOf("P1", "P2")
        val children = mapOf("P1" to mutableStateListOf("P1a", "P1b"), "P2" to mutableStateListOf("P2a", "P2b"))
        val upLabel = if (labels) "Move up" else null
        val downLabel = if (labels) "Move down" else null
        val extra = if (labels) listOf(CustomAccessibilityAction("Expand") { true }) else emptyList()
        val fill = if (rowFill != null) Modifier.background(rowFill) else Modifier
        rule.setContent {
            PreviewTheme(dark = false) {
                liftFill = MaterialTheme.colorScheme.surfaceContainerHigh
                listState = rememberLazyListState()
                val tree = @Composable { host: LazyListState? ->
                    ReorderableColumn(
                        items = parents,
                        key = { it },
                        onMove = { from, to ->
                            outerMoves += from to to
                            parents.add(to, parents.removeAt(from))
                        },
                        moveUpLabel = upLabel,
                        moveDownLabel = downLabel,
                        onDragStart = { outerStarts += it },
                        dragArea = ReorderDragArea.Row,
                        scrollState = host,
                    ) { parent, _, _ ->
                        Row(Modifier.fillMaxWidth().height(56.dp).testTag("row-$parent").reorderRow().then(if (parent == "P2") fill else Modifier)) {
                            Text(parent, Modifier.weight(1f))
                            Box(Modifier.size(48.dp).testTag("handle-$parent").dragHandle())
                        }
                        val list = children.getValue(parent)
                        ReorderableColumn(
                            items = list,
                            key = { it },
                            onMove = { from, to ->
                                innerMoves.getValue(parent) += from to to
                                list.add(to, list.removeAt(from))
                            },
                            moveUpLabel = upLabel,
                            moveDownLabel = downLabel,
                            onDragStart = { innerStarts.getValue(parent) += it },
                            dragArea = ReorderDragArea.Row,
                            scrollState = host,
                        ) { child, _, _ ->
                            Row(Modifier.fillMaxWidth().height(56.dp).testTag("row-$child").reorderRow(extra).then(if (parent == "P2") fill else Modifier)) {
                                Text(child, Modifier.weight(1f))
                                Box(Modifier.size(48.dp).testTag("handle-$child").dragHandle())
                            }
                        }
                    }
                }
                if (hosted) {
                    LazyColumn(Modifier.height(300.dp).fillMaxWidth(), state = listState) {
                        item { Spacer(Modifier.height(600.dp)) }
                        item { tree(listState) }
                    }
                } else {
                    Column { tree(null) }
                }
            }
        }
    }

    private fun actions(text: String) = rule.onNodeWithText(text)
        .fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty().map { it.label }

    @Test
    fun nestedHandleDragMovesChildOnly() {
        setNested()
        rule.onNodeWithTag("handle-P1a").swipeDown(1.2f)
        rule.waitForIdle()
        assertEquals(listOf(0 to 1), innerMoves.getValue("P1"))
        assertTrue(outerMoves.isEmpty())
        assertTrue(outerStarts.isEmpty())
    }

    @Test
    fun innerLongPressDoesNotLiftOuter() {
        setNested()
        rule.onNodeWithTag("row-P1a").performTouchInput {
            down(center)
            advanceEventTime(1000)
            moveBy(Offset(0f, 3 * 56.dp.toPx()))
            up()
        }
        rule.waitForIdle()
        assertEquals(listOf(0), innerStarts.getValue("P1"))
        assertEquals(listOf(0 to 1), innerMoves.getValue("P1")) // clamped to its own last slot
        assertTrue(outerStarts.isEmpty())
        assertTrue(outerMoves.isEmpty())
    }

    @Test
    fun nestedDragStaysAmongSiblings() {
        setNested()
        rule.onNodeWithTag("handle-P1b").swipeDown(5f) // far past P2's rows
        rule.waitForIdle()
        assertEquals(listOf(1), innerStarts.getValue("P1"))
        assertTrue(innerMoves.getValue("P1").isEmpty()) // target clamps to lastIndex 1 = from
        assertTrue(innerMoves.getValue("P2").isEmpty())
        assertTrue(outerMoves.isEmpty())
    }

    @Test
    fun outerDragCarriesSubtree() {
        setNested()
        val childTop = rule.onNodeWithTag("row-P1a").getBoundsInRoot().top
        val handle = rule.onNodeWithTag("handle-P1")
        handle.performTouchInput {
            down(center)
            moveBy(Offset(0f, 2.5f * 56.dp.toPx()))
        }
        rule.waitForIdle()
        // The lifted parent's slot holds its children: they follow the finger with it.
        assertTrue(rule.onNodeWithTag("row-P1a").getBoundsInRoot().top > childTop + 100.dp)
        handle.performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(listOf(0 to 1), outerMoves) // P1's slot is 3 rows tall: centre 84 + 140 = 224dp
        assertTrue(innerMoves.values.all { it.isEmpty() })
    }

    @Test
    fun liftedChildDrawsOverTheNextSubtree() {
        setNested(rowFill = Color.Red)
        assertEquals(Color.Red, rowPixel("row-P2a"))
        val handle = rule.onNodeWithTag("handle-P1b")
        // P1b (112..168dp) down by two rows: over P2a (224..280dp), past the end of its own subtree.
        handle.performTouchInput {
            down(center)
            moveBy(Offset(0f, 2f * 56.dp.toPx()))
        }
        rule.waitForIdle()
        // P2's slot comes later in the outer column: the lifted child must still draw on top of it.
        assertEquals(liftFill, rowPixel("row-P2a"))
        handle.performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(Color.Red, rowPixel("row-P2a"))
        assertTrue(innerMoves.values.all { it.isEmpty() })
    }

    /** One level of a tree: [rows] each 56dp, [nested] under the rows that have children; R2's rows red. */
    @Composable
    private fun TreeLevel(rows: List<String>, nested: Map<String, List<String>>) {
        ReorderableColumn(items = rows, key = { it }, onMove = { _, _ -> }, dragArea = ReorderDragArea.Row) { row, _, _ ->
            Row(
                Modifier.fillMaxWidth().height(56.dp).testTag("row-$row").reorderRow()
                    .then(if (row.startsWith("R2")) Modifier.background(Color.Red) else Modifier),
            ) {
                Text(row, Modifier.weight(1f))
                Box(Modifier.size(48.dp).testTag("handle-$row").dragHandle())
            }
            nested[row]?.let { TreeLevel(it, nested) }
        }
    }

    @Test
    fun liftedThirdLevelRowDrawsOverTheNextRootSubtree() {
        rule.setContent {
            PreviewTheme(dark = false) {
                liftFill = MaterialTheme.colorScheme.surfaceContainerHigh
                // R1 0..56, M1 56..112, M2 112..168, L1 168..224, L2 224..280 | R2 280..336, R2a 336..392
                TreeLevel(
                    listOf("R1", "R2"),
                    mapOf("R1" to listOf("M1", "M2"), "M2" to listOf("L1", "L2"), "R2" to listOf("R2a")),
                )
            }
        }
        assertEquals(Color.Red, rowPixel("row-R2a"))
        val handle = rule.onNodeWithTag("handle-L2")
        handle.performTouchInput {
            down(center)
            moveBy(Offset(0f, 2f * 56.dp.toPx())) // over R2a
        }
        rule.waitForIdle()
        assertEquals(liftFill, rowPixel("row-R2a"))
        handle.performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(Color.Red, rowPixel("row-R2a"))
    }

    @Test
    fun rowAreaPutsActionsOnRow() {
        setNested(labels = true)
        val child = actions("P1a")
        assertTrue("Move down" in child)
        assertTrue("Expand" in child)
        assertFalse("Move up" in child)
        // The parent's node is its row, not the slot: it holds neither the children nor their actions.
        val parent = actions("P1")
        assertEquals(listOf("Move down"), parent)
        rule.onNodeWithText("P1").assertHeightIsEqualTo(56.dp)
    }

    private fun hostPosition() = rule.runOnIdle {
        listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
    }

    @Test
    fun nestedDragAutoScrollsHost() {
        setNested(hosted = true)
        // 600 + 336 = 936dp of content: scrolled to the end (636dp), P2b sits at 244..300dp of the list.
        rule.runOnIdle { listState.dispatchRawDelta(with(rule.density) { 1000.dp.toPx() }) }
        rule.waitForIdle()
        val before = hostPosition()
        // Frames by hand: an idle wait would run the scroll to the top, taking the card item (and
        // the lifted row) out of the lazy list behind the 600dp spacer.
        rule.mainClock.autoAdvance = false
        val handle = rule.onNodeWithTag("handle-P2b")
        handle.performTouchInput {
            down(center)
            moveBy(Offset(0f, -230.dp.toPx())) // the row's centre to 42dp: inside the 64dp top zone
        }
        handle.hold(160)
        val after = hostPosition()
        handle.performTouchInput { up() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(listOf(1), innerStarts.getValue("P2"))
        assertTrue(
            "host did not scroll back: $before -> $after",
            after.first < before.first || (after.first == before.first && after.second < before.second),
        )
        assertTrue(outerMoves.isEmpty())
    }

    // --- Auto-scroll follows the finger, not the slot's centre: an expanded parent's slot is tall.

    /**
     * A 300dp lazy list: a 200dp spacer, then a Row-area column P { P0..P4 }, Q (P's slot 336dp,
     * the column 200..592dp of the content), then a 600dp spacer; scrolled by [scrolledBy].
     */
    private fun setExpandedParent(scrolledBy: Dp) {
        val parents = mutableStateListOf("P", "Q")
        val children = mutableStateListOf(*List(5) { "P$it" }.toTypedArray())
        rule.setContent {
            PreviewTheme(dark = false) {
                listState = rememberLazyListState()
                LazyColumn(Modifier.height(300.dp).fillMaxWidth(), state = listState) {
                    item { Spacer(Modifier.height(200.dp)) }
                    item {
                        ReorderableColumn(
                            items = parents,
                            key = { it },
                            onMove = { from, to -> outerMoves += from to to },
                            onDragStart = { outerStarts += it },
                            dragArea = ReorderDragArea.Row,
                            scrollState = listState,
                        ) { parent, _, _ ->
                            Row(Modifier.fillMaxWidth().height(56.dp).testTag("row-$parent").reorderRow()) {
                                Text(parent, Modifier.weight(1f))
                                Box(Modifier.size(48.dp).testTag("handle-$parent").dragHandle())
                            }
                            if (parent == "P") {
                                ReorderableColumn(
                                    items = children,
                                    key = { it },
                                    onMove = { _, _ -> },
                                    dragArea = ReorderDragArea.Row,
                                    scrollState = listState,
                                ) { child, _, _ ->
                                    Row(Modifier.fillMaxWidth().height(56.dp).testTag("row-$child").reorderRow()) {
                                        Text(child, Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(600.dp)) }
                }
            }
        }
        val px = with(rule.density) { scrolledBy.toPx() }
        rule.runOnIdle { listState.dispatchRawDelta(px) }
        rule.waitForIdle()
    }

    @Test
    fun expandedParentHeldMidScreenDoesNotAutoScroll() {
        // P's row sits at 120..176dp of the list (finger at 148dp, outside the zones), but its slot's
        // centre is at 120 + 168 = 288dp: inside the bottom zone (236..300dp).
        setExpandedParent(scrolledBy = 80.dp)
        val before = hostPosition()
        rule.mainClock.autoAdvance = false
        val row = rule.onNodeWithTag("row-P")
        row.longPressDown()
        rule.onRoot().hold(500) // on the root: the row may scroll out of view
        val after = hostPosition()
        rule.onRoot().performTouchInput { up() } // the row may have scrolled out of view
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(listOf(0), outerStarts)
        assertEquals(before, after)
    }

    @Test
    fun expandedParentFingerInTopZoneAutoScrolls() {
        // P's row sits at 62..118dp of the list (finger at 90dp, slot centre at 62 + 168 = 230dp: both
        // outside the zones). 60dp up puts the finger at 30dp (top zone), the slot's centre at 170dp.
        setExpandedParent(scrolledBy = 138.dp)
        val before = hostPosition()
        rule.mainClock.autoAdvance = false
        val row = rule.onNodeWithTag("row-P")
        row.longPressDown()
        row.performTouchInput { moveBy(Offset(0f, -60.dp.toPx())) }
        rule.onRoot().hold(500) // on the root: the row may scroll out of view
        val after = hostPosition()
        rule.onRoot().performTouchInput { up() } // the row may have scrolled out of view
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(listOf(0), outerStarts)
        assertTrue(
            "host did not scroll back: $before -> $after",
            after.first < before.first || (after.first == before.first && after.second < before.second),
        )
    }

    // Only one lift per host: two would each run an auto-scroll loop on the same list.

    private fun SemanticsNodeInteraction.centreInRoot(): Offset {
        val bounds = fetchSemanticsNode().boundsInRoot
        return bounds.center
    }

    @Test
    fun innerLiftBlocksOuterDrag() {
        setNested()
        rule.onNodeWithTag("row-P1a").longPressDown()
        assertEquals(listOf(0), innerStarts.getValue("P1"))
        val outerHandle = rule.onNodeWithTag("handle-P1").centreInRoot()
        rule.onRoot().performTouchInput {
            down(1, outerHandle)
            moveBy(1, Offset(0f, 1.2f * 56.dp.toPx()))
            up(1)
        }
        rule.waitForIdle()
        assertTrue(outerStarts.isEmpty())
        rule.onRoot().performTouchInput { up(0) }
        rule.waitForIdle()
        assertTrue(outerMoves.isEmpty())
    }

    @Test
    fun outerLiftBlocksInnerDrag() {
        setNested()
        rule.onNodeWithTag("handle-P2").performTouchInput {
            down(center)
            moveBy(Offset(0f, 0.3f * 56.dp.toPx()))
        }
        rule.waitForIdle()
        assertEquals(listOf(1), outerStarts)
        val innerHandle = rule.onNodeWithTag("handle-P1a").centreInRoot()
        rule.onRoot().performTouchInput {
            down(1, innerHandle)
            moveBy(1, Offset(0f, 1.2f * 56.dp.toPx()))
            up(1)
        }
        rule.waitForIdle()
        assertTrue(innerStarts.values.all { it.isEmpty() })
        assertTrue(innerMoves.values.all { it.isEmpty() })
        rule.onRoot().performTouchInput { up(0) }
        rule.waitForIdle()
    }
}
