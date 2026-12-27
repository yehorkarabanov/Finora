package com.yehor.finora.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * How much of the screen bottom the floating nav bar covers: the bar, its margins and the system
 * navigation inset (`MaterialTheme.barRoom.content` + inset), or 0 while the bar is hidden. Screens are
 * drawn edge to edge, under the bar, so content scrolls behind it; each screen adds this to the bottom
 * of its scrolling content (and to anything it anchors to the bottom) so the last row still scrolls clear.
 */
val LocalShellBottomPadding = compositionLocalOf { 0.dp }

/** The current [LocalShellBottomPadding]. */
val shellBottomPadding: Dp
    @Composable @ReadOnlyComposable
    get() = LocalShellBottomPadding.current
