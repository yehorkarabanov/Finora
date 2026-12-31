package com.yehor.finora.designsystem.chart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import com.yehor.finora.designsystem.nothing.chart.ShareDots
import com.yehor.finora.designsystem.theme.ChartLook
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.PillShape

/** One value beside the largest of a list: a thin bar, or a row of dots. [fraction] is read only while drawing. */
@Composable
fun ShareBar(fraction: () -> Float, color: Color, modifier: Modifier = Modifier) {
    when (LocalFinoraStyle.current.charts) {
        ChartLook.Smooth -> Spacer(
            modifier
                .fillMaxWidth()
                .height(FinoraSize.track)
                .clip(PillShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .drawBehind {
                    val part = fraction().coerceIn(0f, 1f)
                    if (part > 0f) drawRoundRect(color, size = Size(size.width * part, size.height), cornerRadius = CornerRadius(size.height / 2f))
                },
        )
        ChartLook.Dots -> ShareDots(fraction, color, modifier)
    }
}
