package com.yehor.finora.designsystem.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * Obsidian Wealth geometry: controls (buttons, chips, nav bar, FAB) are full pills ([PillShape]);
 * every other surface takes one radius from [FinoraRadius] / [FinoraShape]. No raw
 * `RoundedCornerShape(N.dp)` outside this package.
 */

/** Corner radius scale. */
object FinoraRadius {
    /** Corners where connected slices of a stack meet (`sliceShape`). */
    val xs: Dp = 4.dp

    /** Small badges, thumbnails. */
    val sm: Dp = 8.dp

    /** Icon tiles, chart tooltips, small inner surfaces. */
    val md: Dp = 12.dp

    /** Inner cards, tiles, wheels, inputs, snackbars. */
    val lg: Dp = 16.dp

    /** Cards and grouped lists. */
    val xl: Dp = 24.dp

    /** Sheets and dialogs. */
    val sheet: Dp = 28.dp

    /** The drawn phone of the guide: the corner of its screen ([sheet]) plus its 10dp rim. */
    val phone: Dp = 38.dp
}

/** Shapes for the [FinoraRadius] scale. */
object FinoraShape {
    val sm = RoundedCornerShape(FinoraRadius.sm)
    val md = RoundedCornerShape(FinoraRadius.md)
    val lg = RoundedCornerShape(FinoraRadius.lg)
    val xl = RoundedCornerShape(FinoraRadius.xl)
    val sheet = RoundedCornerShape(FinoraRadius.sheet)
    val phone = RoundedCornerShape(FinoraRadius.phone)

    /** Bottom sheet: only the top corners are rounded. */
    val sheetTop = RoundedCornerShape(topStart = FinoraRadius.sheet, topEnd = FinoraRadius.sheet)
}

/** M3 slots on the same scale, for the M3 components that read `MaterialTheme.shapes`. */
val FinoraShapes = Shapes(
    extraSmall = FinoraShape.sm,
    small = FinoraShape.md,
    medium = FinoraShape.lg,
    large = FinoraShape.xl,
    extraLarge = FinoraShape.sheet,
)

/** Pill for buttons, chips and selectors. */
val PillShape = RoundedCornerShape(50)

/** Layer-1 container outline: 1px white at 8% (dark). Light theme uses a black hairline instead. */
fun hairline(isDark: Boolean) = BorderStroke(1.dp, if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f))
