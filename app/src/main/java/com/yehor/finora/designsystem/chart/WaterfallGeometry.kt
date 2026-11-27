package com.yehor.finora.designsystem.chart

import kotlin.math.max
import kotlin.math.min

enum class WaterfallKind { TOTAL, DELTA }

/** One bar as fractions of the track width, 0f..1f; start <= end. */
data class WaterfallSpan(val start: Float, val end: Float)

/** zero = x of 0 when the domain crosses 0, else null. */
data class WaterfallLayout(val spans: List<WaterfallSpan>, val zero: Float?)

/**
 * Lays out a waterfall: TOTAL bars run from 0 to their value and reset the running sum;
 * DELTA bars float from the running sum by their value. Works in Double to avoid Long overflow.
 */
fun waterfallLayout(values: List<Long>, kinds: List<WaterfallKind>): WaterfallLayout {
    require(values.size == kinds.size) { "values and kinds must have the same size" }

    val bars = ArrayList<Pair<Double, Double>>(values.size)
    var running = 0.0
    val points = ArrayList<Double>(values.size * 2 + 1).apply { add(0.0) }
    for (i in values.indices) {
        val v = values[i].toDouble()
        val bar = when (kinds[i]) {
            WaterfallKind.TOTAL -> {
                running = v
                min(0.0, v) to max(0.0, v)
            }
            WaterfallKind.DELTA -> {
                val from = running
                val to = running + v
                running = to
                min(from, to) to max(from, to)
            }
        }
        bars += bar
        points += bar.first
        points += bar.second
    }

    val lo = points.min()
    val hi = points.max()
    val range = hi - lo
    if (range == 0.0) {
        return WaterfallLayout(List(values.size) { WaterfallSpan(0f, 0f) }, zero = null)
    }

    fun map(x: Double): Float = ((x - lo) / range).toFloat()

    val spans = bars.map { (s, e) -> WaterfallSpan(map(s), map(e)) }
    val zero = if (lo < 0.0 && 0.0 < hi) map(0.0) else null
    return WaterfallLayout(spans, zero)
}
