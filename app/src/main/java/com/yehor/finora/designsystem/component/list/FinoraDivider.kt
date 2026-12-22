package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline

/** The one horizontal separator: a 1dp `hairline` line across the width, inset by [start] and [end]. */
@Composable
fun FinoraDivider(modifier: Modifier = Modifier, start: Dp = 0.dp, end: Dp = 0.dp) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = start, end = end)
            .height(FinoraSize.hairline)
            .background(hairline(MaterialTheme.finance.isDark).brush),
    )
}

/** A 1dp-wide `hairline` line of [height], for figures side by side. */
@Composable
fun FinoraVerticalDivider(modifier: Modifier = Modifier, height: Dp = FinoraSize.badge) {
    Box(
        modifier
            .width(FinoraSize.hairline)
            .height(height)
            .background(hairline(MaterialTheme.finance.isDark).brush),
    )
}
