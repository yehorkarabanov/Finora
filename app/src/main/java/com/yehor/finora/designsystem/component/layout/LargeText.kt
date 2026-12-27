package com.yehor.finora.designsystem.component.layout

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity

/** From this font scale on a row has no room for a name and an amount (or a pill) side by side: "Mai…", "Ba-nk". */
private const val LARGE_TEXT_SCALE = 1.5f

/** Whether rows should drop or move what stands beside a name, so the name stays readable. */
@Composable
fun isLargeText(): Boolean = LocalDensity.current.fontScale >= LARGE_TEXT_SCALE
