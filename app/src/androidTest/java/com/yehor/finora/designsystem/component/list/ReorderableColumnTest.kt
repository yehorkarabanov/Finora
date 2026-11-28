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
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertTopPositionInRootIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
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

    /** [editOnDragStart]: like the Accounts tab, a pick-up switches `handleDrag` on mid-drag. */
    private fun setList(
        handleDrag: Boolean = true,
        moveUpLabel: String? = null,
        moveDownLabel: String? = null,
        editOnDragStart: Boolean = false,
    ) {
        val items = mutableStateListOf("A", "B", "C")
        var edit by mutableStateOf(handleDrag)
        rule.setContent {
            PreviewTheme(dark = false) {
                scroll = rememberScrollState()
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
                        },
                    ) { item, _, _ ->
                        Row(Modifier.fillMaxWidth().height(56.dp).testTag("row-$item")) {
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
        var longPressMs = 0L
        row.performTouchInput {
            longPressMs = viewConfiguration.longPressTimeoutMillis
            down(center)
        }
        // No event follows the down, so the long-press timeout runs on the test clock.
        rule.mainClock.advanceTimeBy(longPressMs + 100)
        rule.waitForIdle()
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
}
