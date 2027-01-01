package com.yehor.finora.designsystem.nothing.dots

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.yehor.finora.designsystem.component.display.CaretMap
import com.yehor.finora.designsystem.component.display.FigureMotion
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.LocalTouches
import com.yehor.finora.designsystem.motion.playUntilTouch
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import kotlin.math.ceil
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull

/** Radius of a dot, as a part of the distance between two. */
private const val DOT_SIZE = 0.43f

/**
 * [parts] in round dots [pitch] sp apart, the small ones [smallPitch], on one bottom line. When there is not enough room the
 * dots move closer together, so the figure is always whole. Screen readers get [read]. With [motion] the dots light up one
 * after another, once: a figure that comes back into view is lit.
 */
@Composable
internal fun DotFigure(
    parts: List<FigurePart>,
    read: String,
    pitch: Float,
    smallPitch: Float,
    color: Color,
    font: TextStyle,
    modifier: Modifier = Modifier,
    motion: FigureMotion = FigureMotion.None,
    onCaretMap: (CaretMap) -> Unit = {},
) {
    val measurer = rememberTextMeasurer()
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    var scene by remember { mutableStateOf<FigureScene?>(null) }
    val plays = if (rememberReduceMotion() || LocalInspectionMode.current) FigureMotion.None else motion
    // What was already seen lit does not light up again.
    val seen = rememberSaveable { mutableStateOf<Int?>(null) }
    val touches = LocalTouches.current
    LaunchedEffect(touches) {
        snapshotFlow { scene }.filterNotNull().collectLatest {
            seen.value = it.text.hashCode()
            if (it.wholeMs > 0f) it.clock.playUntilTouch(it.wholeMs, FinoraMotion.dotClock(it.wholeMs.toInt()), touches)
        }
    }
    Layout(
        modifier = modifier
            .semantics { text = AnnotatedString(read) }
            .drawBehind { scene?.let { draw(it, color, quiet) } },
    ) { _, constraints ->
        val step = dotStep(pitch)
        val small = dotStep(smallPitch)
        val natural = FigureDrawing(parts, step, small, font, measurer, this)
        val fits = if (natural.width <= constraints.maxWidth) {
            natural
        } else {
            val scale = constraints.maxWidth / natural.width
            FigureDrawing(parts, step * scale, small * scale, font, measurer, this)
        }
        // The clock is read only for where a change begins: its ticks must not measure the figure again.
        val changed = Snapshot.withoutReadObservation {
            val shown = scene
            when {
                shown?.drawing?.sameAs(fits) == true -> null
                shown != null -> shown.next(fits, read, plays)
                plays == FigureMotion.Value && seen.value != read.hashCode() -> FigureScene.lightingUp(fits, read)
                else -> FigureScene.lit(fits, read)
            }
        }
        if (changed != null) {
            scene = changed
            onCaretMap(fits)
        }
        val width = ceil(fits.width).toInt().coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = ceil(fits.height).toInt().coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {}
    }
}

/** Large text grows less than small text at a large font scale, and a figure is large text: its height is what gets scaled. */
private fun Density.dotStep(pitch: Float): Float = (pitch * DOT_ROWS).sp.toPx() / DOT_ROWS

private fun DrawScope.draw(scene: FigureScene, color: Color, quiet: Color) {
    val figure = scene.drawing
    val ms = scene.clock.value
    if (ms >= scene.wholeMs) {
        figure.pieces.forEach { piece ->
            drawPoints(piece.points, PointMode.Points, if (piece.part.quiet) quiet else color, strokeWidth = DOT_SIZE * piece.step * 2, cap = StrokeCap.Round)
            piece.written?.let { drawSymbol(it, color, piece.left, figure.height, 1f) }
        }
        return
    }
    scene.gone.forEach { gone -> drawGlyph(gone.glyph, if (gone.glyph.quiet) quiet else color, figure.height, gone.shift) { column, row -> gone.light(column, row, ms) } }
    figure.glyphs.forEachIndexed { index, glyph ->
        drawGlyph(glyph, if (glyph.quiet) quiet else color, figure.height, scene.shift(index, ms)) { column, row -> scene.light(index, column, row, ms) }
    }
}

private inline fun DrawScope.drawGlyph(glyph: FigureDrawing.Glyph, color: Color, height: Float, shift: Float, light: (column: Int, row: Int) -> Float) {
    glyph.points.forEachIndexed { index, point ->
        val lit = light(glyph.cells[index].x, glyph.cells[index].y)
        if (lit > 0f) drawCircle(color, DOT_SIZE * glyph.step * grown(lit), Offset(point.x + shift, point.y), alpha = lit)
    }
    glyph.written?.let { drawSymbol(it, color, glyph.left + shift, height, light(0, 0)) }
}

private fun DrawScope.drawSymbol(symbol: TextLayoutResult, color: Color, left: Float, height: Float, alpha: Float) =
    drawText(symbol, color, Offset(left, height - symbol.firstBaseline), alpha)
