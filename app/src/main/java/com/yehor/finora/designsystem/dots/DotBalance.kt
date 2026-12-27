package com.yehor.finora.designsystem.dots

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/** Dots on each side of the middle one. */
private const val SIDE_DOTS = 12
private val BalanceHeight = 8.dp

/** Radii in dp where the dots have room, and how much a line needs per dot for that. */
private const val MIDDLE_DOT = 2.2f
private const val AMOUNT_DOT = 3.3f
private const val EMPTY_DOT = 1.3f
private const val FULL_STEP = 7.5f

private const val MIDDLE_ALPHA = 0.9f
private const val EMPTY_ALPHA = 0.35f

/** How many dots beside the middle one are lit, below zero to the left: [largest] fills a [side], and any amount has one. */
internal fun sideDots(amount: Long, largest: Long, side: Int = SIDE_DOTS): Int {
    if (amount == 0L || largest == 0L) return 0
    // In Double: the largest amounts times the dots do not fit a Long.
    val dots = (abs(amount.toDouble()) / abs(largest.toDouble()) * side).roundToInt().coerceIn(1, side)
    return dots * amount.sign
}

/**
 * What one of several people gets, to the right in [color], or owes, to the left; [largest] is the largest difference among
 * them, in the same currency. Silent: the amount beside it says the same.
 */
@Composable
fun DotBalance(amount: Long, largest: Long, color: Color, modifier: Modifier = Modifier) {
    val rest = MaterialTheme.colorScheme.onSurfaceVariant
    val appear = rememberDotsAppear(sideDots(amount, largest))
    Canvas(modifier.fillMaxWidth().height(BalanceHeight)) {
        val step = size.width / (2 * SIDE_DOTS + 1)
        val unit = minOf(density, step / FULL_STEP)
        for (place in -SIDE_DOTS..SIDE_DOTS) {
            val center = Offset((place + SIDE_DOTS + 0.5f) * step, size.height / 2)
            if (place == 0) {
                drawCircle(rest, MIDDLE_DOT * unit, center, MIDDLE_ALPHA)
                continue
            }
            val light = turning(place.isBeside(appear.before ?: 0), place.isBeside(appear.shown), appear.light(abs(place).toFloat() / SIDE_DOTS))
            drawCircle(lerp(rest, color, light), lerp(EMPTY_DOT, AMOUNT_DOT, light) * unit, center, lerp(EMPTY_ALPHA, 1f, light))
        }
    }
}

/** Whether this place is one of [lit] dots, counted from the middle to one side. */
private fun Int.isBeside(lit: Int): Boolean = sign == lit.sign && abs(this) <= abs(lit)
