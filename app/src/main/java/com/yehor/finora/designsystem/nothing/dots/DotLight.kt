package com.yehor.finora.designsystem.nothing.dots

import com.yehor.finora.designsystem.motion.FinoraMotion
import kotlin.math.hypot

/** How far something that takes [lengthMs] is, [ms] after its start. */
internal fun eased(ms: Float, lengthMs: Int): Float = FinoraMotion.EaseOut.transform((ms / lengthMs).coerceIn(0f, 1f))

/** The dots of one character: each takes [lightMs], and waits [columnMs] and [rowMs] for every one to its left and above it. */
class DotPace(val columnMs: Int, val rowMs: Int, val lightMs: Int) {
    internal fun light(column: Float, row: Float, ms: Float): Float = eased(ms - column * columnMs - row * rowMs, lightMs)

    /** When the last dot of a character with [columns] is lit. */
    internal fun length(columns: Float): Float = columns * columnMs + (DOT_ROWS - 1) * rowMs + lightMs
}

/** A whole field of dots in [wholeMs]: each takes [lightMs] and waits [rowMs], or less in a high field, for every one under it. */
class SweepPace(val wholeMs: Int, val rowMs: Int, val lightMs: Int)

/** Lights [columns] of up to [rows] dots one after another. Rows count from where a column begins. */
internal class DotSweep(columns: Int, rows: Int, private val pace: SweepPace) {
    private val columnMs: Float
    private val rowMs: Float

    init {
        val waits = (pace.wholeMs - pace.lightMs).toFloat()
        rowMs = if (rows > 1) minOf(pace.rowMs.toFloat(), waits / (if (columns > 1) 2 else 1) / (rows - 1)) else 0f
        columnMs = if (columns > 1) (waits - rowMs * (rows - 1).coerceAtLeast(0)) / (columns - 1) else 0f
    }

    fun light(column: Int, row: Int, ms: Float): Float = eased(ms - column * columnMs - row * rowMs, pace.lightMs)
}

/** A dot grows while it lights up. */
internal fun grown(light: Float): Float = 0.4f + 0.6f * light

/** How far [column] and [row] are from the middle of a drawing, in dots. */
internal fun fromMiddle(column: Int, row: Int, middleColumn: Int, middleRow: Int): Float = hypot((column - middleColumn).toFloat(), (row - middleRow).toFloat())
