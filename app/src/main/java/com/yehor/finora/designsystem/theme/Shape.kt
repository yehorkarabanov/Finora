package com.yehor.finora.designsystem.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * Controls (buttons, chips, nav bar, FAB) are pills ([PillShape]); every other surface takes one radius from
 * [FinoraRadius] / [FinoraShape]. All of them come from the theme ([FinoraStyle]). No raw `RoundedCornerShape(N.dp)` outside this
 * package.
 */

/** The corners of the app. The shapes are built once, not on every read. */
@Immutable
data class StyleShapes(
    /** Corners where connected slices of a stack meet (`sliceShape`). */
    val xs: Dp,
    /** Small badges, thumbnails. */
    val sm: Dp,
    /** Icon tiles, chart tooltips, small inner surfaces. */
    val md: Dp,
    /** Inner cards, tiles, wheels, inputs, snackbars. */
    val lg: Dp,
    /** Cards and grouped lists. */
    val xl: Dp,
    /** Sheets and dialogs. */
    val sheet: Dp,
    /** Buttons, chips and selectors. */
    val pill: RoundedCornerShape,
) {
    internal val smShape = RoundedCornerShape(sm)
    internal val mdShape = RoundedCornerShape(md)
    internal val lgShape = RoundedCornerShape(lg)
    internal val xlShape = RoundedCornerShape(xl)
    internal val sheetShape = RoundedCornerShape(sheet)
    internal val sheetTopShape = RoundedCornerShape(topStart = sheet, topEnd = sheet)

    /** M3 slots on the same scale, for the M3 components that read `MaterialTheme.shapes`. */
    val material = Shapes(extraSmall = smShape, small = mdShape, medium = lgShape, large = xlShape, extraLarge = sheetShape)
}

internal val FinoraShapes = StyleShapes(
    xs = 4.dp,
    sm = 8.dp,
    md = 12.dp,
    lg = 16.dp,
    xl = 24.dp,
    sheet = 28.dp,
    pill = RoundedCornerShape(50),
)

/** Squares and cards of the second style are less round than its pills. */
internal val NothingShapes = FinoraShapes.copy(lg = 20.dp, xl = 20.dp)

/** Corner radius scale; what each step is for stands at [StyleShapes]. */
object FinoraRadius {
    val xs: Dp @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.shapes.xs
    val sm: Dp @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.shapes.sm
    val md: Dp @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.shapes.md
    val lg: Dp @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.shapes.lg
    val xl: Dp @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.shapes.xl
    val sheet: Dp @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.shapes.sheet
}

/** Shapes for the [FinoraRadius] scale. */
object FinoraShape {
    val sm: RoundedCornerShape @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.shapes.smShape
    val md: RoundedCornerShape @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.shapes.mdShape
    val lg: RoundedCornerShape @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.shapes.lgShape
    val xl: RoundedCornerShape @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.shapes.xlShape
    val sheet: RoundedCornerShape @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.shapes.sheetShape

    /** Bottom sheet: only the top corners are rounded. */
    val sheetTop: RoundedCornerShape @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.shapes.sheetTopShape
}

/** Pill for buttons, chips and selectors. */
val PillShape: RoundedCornerShape @Composable @ReadOnlyComposable get() = LocalFinoraStyle.current.shapes.pill

/** The thin outline of cards and pills: white at 8% in dark, black at 6% in light. Glass has none. */
@Composable
@ReadOnlyComposable
fun hairline(): BorderStroke = when (val card = LocalFinoraStyle.current.card) {
    is CardLook.Outlined -> card.outline
    is CardLook.Glass -> NoOutline
}

private val NoOutline = BorderStroke(FinoraSize.hairline, Color.Transparent)

/** The line between two rows, for one that cannot be a `FinoraDivider`. */
@Composable
@ReadOnlyComposable
fun dividerBrush(): Brush = when (val card = LocalFinoraStyle.current.card) {
    is CardLook.Outlined -> card.outline.brush
    is CardLook.Glass -> SolidColor(card.divider)
}
