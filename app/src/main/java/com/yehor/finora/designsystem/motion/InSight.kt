package com.yehor.finora.designsystem.motion

import androidx.compose.runtime.compositionLocalOf

/**
 * Whether the content can be seen. False for something composed ahead of time, such as the next page of a `SwipeSquare`: an
 * animation that plays when it is first seen waits for it.
 */
val LocalInSight = compositionLocalOf { true }
