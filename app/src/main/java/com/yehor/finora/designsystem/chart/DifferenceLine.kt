package com.yehor.finora.designsystem.chart

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.yehor.finora.designsystem.nothing.dots.DotBalance
import com.yehor.finora.designsystem.theme.hasDots

/**
 * Under somebody's row: what they get, to the right of a middle dot, or owe, to the left, against the [largest] difference in the
 * same currency. Nothing at all in a look without dots. Silent: the row has the amount.
 */
@Composable
fun DifferenceLine(amount: Long, largest: Long, color: Color, modifier: Modifier = Modifier) {
    if (hasDots()) DotBalance(amount, largest, color, modifier)
}
