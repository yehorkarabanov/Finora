package com.yehor.finora.designsystem.nothing.bar

/** Which of [count] places side by side the finger is over: [along] is how far it is from the start of a row [width] wide. Past its ends, the last one there. */
internal fun pickedPlace(along: Float, width: Float, count: Int): Int =
    if (width <= 0f || count <= 1) 0 else (along / width * count).toInt().coerceIn(0, count - 1)

/**
 * Which row of a held tab the finger is on, by its height alone: [up] is how far it is above the upper edge of the tabs.
 * [heights] are the rows, the nearest first; the [gap] under a row belongs to it.
 */
internal fun pickedRow(up: Float, heights: IntArray, gap: Int): Int? {
    if (up <= 0f) return null
    var top = 0
    heights.forEachIndexed { index, height ->
        top += gap + height
        if (up <= top) return index
    }
    return null
}
