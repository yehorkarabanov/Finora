package com.yehor.finora.designsystem.chart

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.finora.chart.RoundedSplitBar
import com.yehor.finora.designsystem.nothing.chart.HundredDots
import com.yehor.finora.designsystem.theme.ChartLook
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

/** Horizontal bar split into rounded segments sized by normalised weight, 4dp gaps between; or a hundred dots, as high as they need. */
@Composable
fun SplitBar(
    parts: List<Pair<Float, Color>>,
    modifier: Modifier = Modifier,
    height: Dp = Dimens.Chart.SplitHeight,
) {
    SplitBar(parts = { parts }, modifier = modifier, height = height)
}

/**
 * [SplitBar] whose [parts] are read only while drawing, so animated weights redraw the bar without
 * recomposing it.
 */
@Composable
fun SplitBar(
    parts: () -> List<Pair<Float, Color>>,
    modifier: Modifier = Modifier,
    height: Dp = Dimens.Chart.SplitHeight,
) {
    when (LocalFinoraStyle.current.charts) {
        ChartLook.Smooth -> RoundedSplitBar(parts, modifier, height)
        ChartLook.Dots -> HundredDots(parts, modifier)
    }
}

