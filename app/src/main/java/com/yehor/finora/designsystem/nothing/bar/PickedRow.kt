package com.yehor.finora.designsystem.nothing.bar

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
