package com.yehor.finora.ui.operations

import androidx.compose.animation.core.animate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.motion.FinoraMotion
import java.util.TreeMap
import kotlin.math.roundToInt

private const val ROW_MS = 300f
private const val ROW_STEP_MS = 45
private const val DAY_STEP_MS = 55
private const val LIGHT_DELAY_MS = 40f
private const val LIGHT_MS = 200f

/** From here on the rows of a day come together, and so do the days: a long list is not waited for. */
private const val LAST_STEP = 8

private const val WHOLE_MS = LAST_STEP * (ROW_STEP_MS + DAY_STEP_MS) + ROW_MS

private fun startOf(day: Int, row: Int): Int = day.coerceAtMost(LAST_STEP) * DAY_STEP_MS + row.coerceAtMost(LAST_STEP) * ROW_STEP_MS

/** How much of a row has come out [elapsed] ms after the list began to open. */
internal fun rowOut(elapsed: Float, day: Int, row: Int): Float =
    FinoraMotion.EaseDrawer.transform(((elapsed - startOf(day, row)) / ROW_MS).coerceIn(0f, 1f))

/** How solid its words are then. */
internal fun rowLight(elapsed: Float, day: Int, row: Int): Float =
    FinoraMotion.EaseOut.transform(((elapsed - startOf(day, row) - LIGHT_DELAY_MS) / LIGHT_MS).coerceIn(0f, 1f))

/**
 * The days of the list opening out of their dates: the rows slide out one after another, each from behind the one above it, and
 * push the edge of the card down. It only draws: every item is where it will be, moved up by what has not come out above it.
 * So no more items are composed than are seen at the end, and it can end at any moment.
 */
@Stable
internal class DayOpening {
    var isRunning by mutableStateOf(false)
        private set
    private var elapsed by mutableFloatStateOf(WHOLE_MS)

    /** What was on screen when new rows were asked for; the next ones open. Null when nothing is expected. */
    private var before: Any? = null

    private class Item(val day: Int, val row: Int, val height: Int)

    /** By the place in the list. The items above one are measured before it is placed. */
    private val items = TreeMap<Int, Item>()

    /** The rows that come after [shown] will open. */
    fun expect(shown: Any = Nothing) {
        before = shown
    }

    /** Call while composing, before the list: [rows] are those it is going to show. */
    fun onRows(rows: Any) {
        val waited = before ?: return
        if (rows === waited) return
        before = null
        items.clear()
        elapsed = 0f
        isRunning = true
    }

    /** Nothing new is coming after all. */
    fun forget() {
        before = null
    }

    fun end() {
        before = null
        isRunning = false
        elapsed = WHOLE_MS
    }

    suspend fun play() {
        animate(0f, WHOLE_MS, animationSpec = FinoraMotion.daysOpening(WHOLE_MS.toInt())) { value, _ -> elapsed = value }
        end()
    }

    fun measured(index: Int, day: Int, row: Int, height: Int) {
        items[index] = Item(day, row, height)
    }

    private fun out(item: Item) = if (item.row < 0) 1f else rowOut(elapsed, item.day, item.row)

    fun outOf(index: Int): Float = items[index]?.let(::out) ?: 1f

    fun lightOf(day: Int, row: Int): Float = rowLight(elapsed, day, row)

    /** How much is still missing above the item at [index], in px. */
    fun missingAbove(index: Int): Float = items.headMap(index).values.fold(0f) { sum, item -> sum + item.height * (1f - out(item)) }

    /** How much of the same card is seen below the item at [index], in px. */
    fun seenBelow(index: Int): Float {
        val day = items[index]?.day ?: return 0f
        return items.tailMap(index, false).values.takeWhile { it.day == day }.fold(0f) { sum, item -> sum + item.height * out(item) }
    }

    private object Nothing
}

@Composable
internal fun DayOpeningEffect(opening: DayOpening) {
    LaunchedEffect(opening.isRunning) { if (opening.isRunning) opening.play() }
}

/** A finger on the list has the rows in their places at once. */
internal fun Modifier.endsOpening(opening: DayOpening): Modifier = if (!opening.isRunning) this else pointerInput(opening) {
    awaitPointerEventScope {
        awaitPointerEvent(PointerEventPass.Initial)
        opening.end()
    }
}

/** One item of the list, at [index] of it: the date of a [day] (without a [row]) or a row under it. What is the lowest of the card has round corners. */
internal fun Modifier.opensWithDay(opening: DayOpening, index: Int, day: Int, row: Int, corner: Dp): Modifier = if (!opening.isRunning) this else {
    val edge = Path()
    layout { measurable, constraints ->
        val item = measurable.measure(constraints)
        opening.measured(index, day, row, item.height)
        layout(item.width, item.height) {
            item.place(0, -(opening.missingAbove(index) + (1f - opening.outOf(index)) * item.height).roundToInt())
        }
    }.drawWithContent {
        val hidden = (1f - opening.outOf(index)) * size.height
        if (hidden >= size.height - 0.5f) return@drawWithContent
        val round = CornerRadius((corner.toPx() - opening.seenBelow(index)).coerceIn(0f, corner.toPx()))
        edge.rewind()
        edge.addRoundRect(RoundRect(0f, hidden, size.width, size.height, bottomLeftCornerRadius = round, bottomRightCornerRadius = round))
        clipPath(edge) { this@drawWithContent.drawContent() }
    }
}

/** The words of a row, which get solid a little after it has begun to come out. */
internal fun Modifier.lightsWithDay(opening: DayOpening, day: Int, row: Int): Modifier =
    if (!opening.isRunning) this else graphicsLayer { alpha = opening.lightOf(day, row) }
