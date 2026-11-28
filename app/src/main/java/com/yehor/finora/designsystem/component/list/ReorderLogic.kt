package com.yehor.finora.designsystem.component.list

/**
 * Returns a copy with the element at [from] moved to index [to] (remove, then insert at [to]).
 * Returns this list unchanged when `from == to` or either index is out of range.
 */
fun <T> List<T>.moved(from: Int, to: Int): List<T> {
    if (from == to || from !in indices || to !in indices) return this
    val result = toMutableList()
    result.add(to, result.removeAt(from))
    return result
}

/**
 * Returns the slot whose span contains the lifted row's centre after a drag of [deltaPx].
 *
 * The centre is `top(from) + heightsPx[from] / 2 + deltaPx`, where `top(i)` is the prefix sum of
 * [heightsPx] above row `i`. The result is clamped to `0..lastIndex`.
 *
 * Precondition: [heightsPx] is not empty, and [from] is a valid index into it.
 */
internal fun reorderTarget(from: Int, deltaPx: Float, heightsPx: List<Int>): Int {
    require(heightsPx.isNotEmpty()) { "heightsPx must not be empty" }
    var top = 0f
    for (i in 0 until from) top += heightsPx[i]
    val centre = top + heightsPx[from] / 2f + deltaPx
    var bottom = 0f
    for (i in heightsPx.indices) {
        bottom += heightsPx[i]
        if (centre < bottom) return i
    }
    return heightsPx.lastIndex
}

/**
 * Returns the vertical translation in px of the non-lifted row at [index] while the row at [from]
 * is dragged to [target]. Rows between the origin and the target shift by one dragged height to
 * fill the gap: `-draggedHeightPx` when moving down, `+draggedHeightPx` when moving up, else `0`.
 */
internal fun reorderShift(index: Int, from: Int, target: Int, draggedHeightPx: Int): Int = when {
    from < index && index <= target -> -draggedHeightPx
    target <= index && index < from -> draggedHeightPx
    else -> 0
}
