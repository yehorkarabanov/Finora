package com.yehor.finora.designsystem.dots

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.finance
import kotlin.math.abs
import kotlin.math.roundToInt

private const val STRIP_DOTS = 28
private val StripRadius = 3.1.dp
private val StripHeight = 8.dp

/** Of 28 dots, how many are what stays and how many are what moves. */
internal data class StripDots(val stays: Int, val moves: Int)

/**
 * What an operation does to an account, with [before] and [change] in minor units and [change] below zero for money that
 * leaves. Whatever moves has a dot, and so has whatever stays. Null when only the number can say it: nothing moves, or the
 * account is below zero already.
 */
internal fun stripDots(before: Long, change: Long): StripDots? {
    if (change == 0L || before < 0L) return null
    val nothingStays = if (change < 0L) before + change <= 0L else before == 0L
    if (nothingStays) return StripDots(0, STRIP_DOTS)
    // In Double: the sum of two large amounts does not fit a Long.
    val total = if (change < 0L) before.toDouble() else before.toDouble() + change.toDouble()
    val moves = (abs(change.toDouble()) / total * STRIP_DOTS).roundToInt().coerceIn(1, STRIP_DOTS - 1)
    return StripDots(STRIP_DOTS - moves, moves)
}

/** [dots] over the whole width, what moves at the end: green for [incoming] money, else red. The number beside it says the same. */
@Composable
internal fun BalanceStrip(dots: StripDots, incoming: Boolean, modifier: Modifier = Modifier) {
    val stays = MaterialTheme.colorScheme.onSurface
    val moves = if (incoming) MaterialTheme.finance.income else MaterialTheme.finance.expense
    Canvas(modifier.fillMaxWidth().height(StripHeight)) {
        val step = size.width / STRIP_DOTS
        repeat(STRIP_DOTS) { index ->
            drawCircle(if (index < dots.stays) stays else moves, StripRadius.toPx(), Offset((index + 0.5f) * step, size.height / 2))
        }
    }
}
