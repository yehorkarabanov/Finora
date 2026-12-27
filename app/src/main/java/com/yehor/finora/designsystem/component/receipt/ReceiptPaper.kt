package com.yehor.finora.designsystem.component.receipt

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalOnSheet
import kotlin.math.floor

/** Radius of a hole. */
private val HoleRadius = 3.4.dp

/** From the middle of a hole to the middle of the next one. */
private val HoleStep = 12.dp

/** Room above a part: the holes are cut out of it. */
private val PartTop = 14.dp

/** The first part begins under the torn end, not under a seam. */
private val FirstPartTop = 22.dp

/** What of the paper is there from the start while it comes out. */
private val ShortestPaper = 140.dp

/** True for what lies on a receipt: rows, chips and pills are drawn as print on the paper there. */
internal val LocalOnReceipt: ProvidableCompositionLocal<Boolean> = compositionLocalOf { false }

/** Middles of the holes of a seam, in px: one in the middle of [width], the others [step] apart to both sides. */
internal fun holeCenters(width: Float, step: Float, radius: Float): List<Float> {
    if (width <= 0f) return emptyList()
    var side = floor((width / 2 + radius) / step).toInt()
    // One that only touches the edge from outside cuts nothing.
    if (width / 2 - side * step <= -radius) side--
    return (-side..side).map { width / 2 + it * step }
}

/**
 * [parts] under each other on one paper with torn ends and a row of real holes between them: the page shows through.
 * [shown] is how much of the height has come out, from 0 to 1; an unfinished paper has a torn end too. It is read only while
 * drawing. Nothing under the paper can be pressed.
 */
@Composable
internal fun ReceiptPaper(parts: List<@Composable () -> Unit>, modifier: Modifier = Modifier, shown: () -> Float = { 1f }) {
    var seams by remember { mutableStateOf(emptyList<Int>()) }
    val fill = MaterialTheme.colorScheme.surfaceContainerHigh
    CompositionLocalProvider(LocalOnReceipt provides true, LocalOnSheet provides true) {
        Layout(
            content = {
                parts.forEachIndexed { index, part ->
                    Box(
                        Modifier.padding(
                            start = FinoraSpacing.xl,
                            end = FinoraSpacing.xl,
                            top = if (index == 0) FirstPartTop else PartTop,
                            bottom = FinoraSpacing.md,
                        ),
                        propagateMinConstraints = true,
                    ) { part() }
                }
            },
            modifier = modifier
                .semantics { isTraversalGroup = true }
                .pointerInput(Unit) {}
                .drawWithCache {
                    val whole = paperPath(size, seams)
                    val end = tornEnd(size.width)
                    onDrawWithContent {
                        val out = shown()
                        if (out >= 1f) {
                            clipRect {
                                drawPath(whole, fill)
                                this@onDrawWithContent.drawContent()
                            }
                        } else {
                            val height = (size.height * out).coerceAtLeast(minOf(ShortestPaper.toPx(), size.height))
                            // The same two outlines in every frame, only moved: a new one each time costs the GPU too much.
                            clipRect(bottom = height - HoleRadius.toPx()) {
                                drawPath(whole, fill)
                                this@onDrawWithContent.drawContent()
                            }
                            translate(top = height - HoleRadius.toPx()) { drawPath(end, fill) }
                        }
                    }
                },
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val placeables = measurables.map { it.measure(constraints.copy(minWidth = width, minHeight = 0)) }
            val ends = placeables.runningFold(0) { y, part -> y + part.height }
            seams = ends.subList(1, ends.lastIndex.coerceAtLeast(1))
            layout(width, ends.last().coerceIn(constraints.minHeight, constraints.maxHeight)) {
                placeables.forEachIndexed { index, part -> part.place(0, ends[index]) }
            }
        }
    }
}

/** One path for the whole paper: parts with half holes of their own would leave a hairline between them. */
private fun Density.paperPath(size: Size, seams: List<Int>): Path {
    val radius = HoleRadius.toPx()
    val centers = holeCenters(size.width, HoleStep.toPx(), radius)
    // Two rows closer than this would cut each other's holes shut: a seam near the end of an unfinished paper waits.
    val rows = listOf(0f) + seams.map { it.toFloat() }.filter { it < size.height - radius * 2 } + size.height
    return Path().apply {
        fillType = PathFillType.EvenOdd
        addRect(Rect(0f, 0f, size.width, size.height))
        rows.forEach { y -> centers.forEach { x -> addOval(Rect(x - radius, y - radius, x + radius, y + radius)) } }
    }
}

/** The torn end of a paper that is still coming out: a strip as high as half a hole. */
private fun Density.tornEnd(width: Float): Path {
    val radius = HoleRadius.toPx()
    val strip = Path().apply { addRect(Rect(0f, 0f, width, radius)) }
    val holes = Path().apply { holeCenters(width, HoleStep.toPx(), radius).forEach { x -> addOval(Rect(x - radius, 0f, x + radius, radius * 2)) } }
    return Path.combine(PathOperation.Difference, strip, holes)
}
