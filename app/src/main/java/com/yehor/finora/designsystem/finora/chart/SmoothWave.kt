package com.yehor.finora.designsystem.finora.chart

import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import com.yehor.finora.designsystem.chart.ChartBubble
import com.yehor.finora.designsystem.chart.WaveChart
import com.yehor.finora.designsystem.chart.WaveGeometry
import com.yehor.finora.designsystem.chart.WaveGestures
import com.yehor.finora.designsystem.chart.WavePoint
import com.yehor.finora.designsystem.chart.rememberDrawIn
import com.yehor.finora.designsystem.chart.waveTouch
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.ChartAlpha
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.GrainBrush
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.drawGrain
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.rememberGrainAlpha
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * [WaveChart] as a smooth glowing line.
 *
 * All paths are built once per (values, compare, size, zeroLine) and drawn into a cached offscreen
 * layer; animation frames only move the draw-in clip around that layer, the selection marker and the
 * live-point pulse. The canvas extends [FinoraSpacing.lg] beyond the chart's bounds
 * so glow and halos can spill over the edges instead of being cut off.
 */
@Composable
internal fun SmoothWave(
    values: List<Long?>,
    modifier: Modifier,
    compare: List<Long?>?,
    zeroLine: Boolean,
    selectedIndex: Int?,
    onSelect: (Int?) -> Unit,
    label: (Int) -> String,
    gestures: WaveGestures?,
    sparkline: Boolean,
    color: Color?,
    slide: (() -> Float)?,
    live: Boolean,
    movedAt: () -> Long,
) {
    val finance = MaterialTheme.finance
    val scheme = MaterialTheme.colorScheme
    val lineColor = color ?: finance.income
    val grainAlpha = rememberGrainAlpha()
    val reduceMotion = rememberReduceMotion()
    val instant = reduceMotion || LocalInspectionMode.current

    val drawIn = rememberDrawIn(values, instant, movedAt)
    val progress = drawIn.progress
    // Runs only while live: a paused chart settles back to the resting dot and requests no frames.
    val pulse = remember { Animatable(0f) }
    val pulsing = live && !sparkline && !instant
    LaunchedEffect(pulsing) {
        if (pulsing) {
            pulse.animateTo(1f, FinoraMotion.livePulse())
        } else if (pulse.value != 0f) {
            if (instant) pulse.snapTo(0f) else pulse.animateTo(0f, FinoraMotion.pulseRest())
        }
    }

    var size by remember { mutableStateOf(IntSize.Zero) }

    val density = LocalDensity.current
    val padTop = with(density) { (if (sparkline) FinoraSpacing.xs else FinoraSpacing.xxxl).toPx() }
    val padBottom = with(density) { FinoraSpacing.xs.toPx() }
    val bleedPx = with(density) { FinoraSpacing.lg.toPx() }
    val strokePx = with(density) { (if (sparkline) Dimens.Chart.SparklineStroke else Dimens.Chart.WaveStroke).toPx() }
    val w = size.width.toFloat()
    val h = size.height.toFloat()

    val geometry = remember(values, compare, w, h, zeroLine, padTop, padBottom, sparkline) {
        WaveGeometryCache.build(values, compare, w, h, padTop, padBottom, zeroLine, sparkline)
    }
    val below = finance.negative
    val glow = LocalFinoraStyle.current.palette.glow
    val glowAbove = if (color == null) glow else lineColor.copy(alpha = glow.alpha)
    val paints = remember(geometry, lineColor, below, glowAbove, scheme.onSurfaceVariant, strokePx, density) {
        WavePaints(geometry, lineColor, below, glowAbove, scheme.onSurfaceVariant, strokePx, density.density)
    }

    // Selection marker glides between tapped indices on a critically damped spring: it marks a money
    // value, so it never overshoots. During a hold-and-drag scrub it follows the finger with no lag.
    // Instant (no animation) under reduce motion.
    val scrubbing = remember { booleanArrayOf(false) }
    val target = selectedIndex?.takeIf { !sparkline }?.let { geometry.pointAt(it) }
    val selX = remember { Animatable(0f) }
    val selY = remember { Animatable(0f) }
    var animatedIndex by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(target, selectedIndex) {
        if (target == null) {
            animatedIndex = null
            return@LaunchedEffect
        }
        val glide =
            !instant && !scrubbing[0] && animatedIndex != null && animatedIndex != selectedIndex
        animatedIndex = selectedIndex
        if (glide) {
            launch { selX.animateTo(target.x, FinoraMotion.settle()) }
            selY.animateTo(target.y, FinoraMotion.settle())
        } else {
            selX.snapTo(target.x)
            selY.snapTo(target.y)
        }
    }
    val showSelection = target != null && (instant || animatedIndex != null)
    fun markerX(): Float = if (instant) target?.x ?: 0f else selX.value
    fun markerY(): Float = if (instant) target?.y ?: 0f else selY.value

    val touch = if (sparkline) {
        Modifier
    } else {
        Modifier.waveTouch(
            values = values,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            gestures = gestures,
            onGestureStep = drawIn::onGestureStep,
            onScrub = { scrubbing[0] = it },
        )
    }

    val surface = scheme.surface
    val onSurface = scheme.onSurface
    // Draw-only: the touch handlers stay put, so finger deltas are not skewed by the slide.
    val slideLayer = if (slide == null) Modifier else Modifier.graphicsLayer { translationX = slide() * w }
    // The draw-in clip and the (unclipped) zero line sit outside the offscreen layer: the layer's content
    // never reads progress, so its fill, grain and blur glow are rendered once and only the clip moves.
    val reveal = Modifier.drawWithContent {
        val p = progress.value
        if (p >= 1f) drawContent() else clipRect(right = p * size.width) { this@drawWithContent.drawContent() }
        val zeroY = geometry.zeroY
        if (zeroLine && zeroY != null && !sparkline && w > 0f && h > 0f) {
            drawLine(
                onSurface.copy(alpha = ChartAlpha.FAINT),
                Offset(bleedPx, bleedPx + zeroY),
                Offset(bleedPx + w, bleedPx + zeroY),
                strokeWidth = FinoraSize.hairline.toPx(),
                pathEffect = paints.zeroDash,
            )
        }
    }
    Box(modifier
        .then(touch)
        .onSizeChanged { size = it }) {
        Canvas(
            Modifier
                .fillMaxSize()
                .then(slideLayer)
                .bleed(bleedPx.roundToInt())
                .then(reveal)
                .graphicsLayer(compositingStrategy = if (sparkline) CompositingStrategy.Auto else CompositingStrategy.Offscreen),
        ) {
            if (w <= 0f || h <= 0f) return@Canvas
            translate(bleedPx, bleedPx) {
                val b = bleedPx
                val splitY = if (zeroLine) geometry.zeroY else null
                geometry.compare.forEach { drawPath(it, paints.compareColor, style = paints.compareStroke) }
                if (!sparkline) {
                    geometry.runs.forEach { run ->
                        val fill = run.fill ?: return@forEach
                        sides(splitY, w, h, b) { aboveZero ->
                            drawPath(fill, if (aboveZero) paints.fillAbove else paints.fillBelow)
                            drawGrain(GrainBrush, grainAlpha, fill)
                        }
                    }
                    if (!reduceMotion) {
                        drawIntoCanvas { canvas ->
                            geometry.runs.forEach { run ->
                                val native = run.line.asAndroidPath()
                                sides(splitY, w, h, b) { aboveZero ->
                                    canvas.nativeCanvas.drawPath(native, if (aboveZero) paints.glowAbove else paints.glowBelow)
                                }
                            }
                        }
                    }
                }
                geometry.runs.forEach { run ->
                    sides(splitY, w, h, b) { aboveZero ->
                        drawPath(run.line, if (aboveZero) paints.strokeAbove else paints.strokeBelow, style = paints.stroke)
                    }
                }
                geometry.dots.forEach { p ->
                    drawCircle(colorAt(p.y, splitY, lineColor, below), strokePx, Offset(p.x, p.y))
                }
            }
        }
        // Per-frame animation (live-point pulse, selection springs) draws here, outside the offscreen
        // layer above, so it never forces the fill, grain and blur glow to re-render.
        if (!sparkline) {
            // Own (non-offscreen) layer: redrawing it re-records only this node.
            Canvas(Modifier
                .fillMaxSize()
                .then(slideLayer)
                .bleed(bleedPx.roundToInt())
                .graphicsLayer()) {
                if (w <= 0f || h <= 0f) return@Canvas
                translate(bleedPx, bleedPx) {
                    val splitY = if (zeroLine) geometry.zeroY else null
                    val latest = geometry.latest
                    if (latest != null && geometry.latestIndex != selectedIndex) {
                        val appear = ((progress.value - 0.85f) / 0.15f).coerceIn(0f, 1f)
                        if (appear > 0f) {
                            val t = pulse.value
                            val c = colorAt(latest.y, splitY, lineColor, below)
                            val center = Offset(latest.x, latest.y)
                            drawCircle(c.copy(alpha = (ChartAlpha.PULSE + (ChartAlpha.PULSE_END - ChartAlpha.PULSE) * t) * appear), Dimens.Chart.LivePulse.toPx() * (1f + 0.6f * t), center)
                            drawCircle(surface.copy(alpha = appear), Dimens.Chart.LiveRim.toPx(), center)
                            drawCircle(c.copy(alpha = appear), Dimens.Chart.LiveDot.toPx(), center)
                        }
                    }
                    if (showSelection) {
                        val x = markerX()
                        val y = markerY()
                        val c = colorAt(y, splitY, lineColor, below)
                        drawLine(
                            scheme.onSurfaceVariant.copy(alpha = FinoraAlpha.MUTED),
                            Offset(x, padTop),
                            Offset(x, h),
                            strokeWidth = FinoraSize.hairline.toPx(),
                            pathEffect = paints.guideDash,
                        )
                        drawCircle(c.copy(alpha = ChartAlpha.FAINT), Dimens.Chart.PickedGlow.toPx(), Offset(x, y))
                        drawCircle(onSurface, Dimens.Chart.PickedDot.toPx(), Offset(x, y))
                        drawCircle(c, Dimens.Chart.PickedDot.toPx(), Offset(x, y), style = paints.ring)
                    }
                }
            }
        }
        val sel = selectedIndex
        if (showSelection && w > 0f) {
            ChartBubble(label(sel), slideLayer) { width ->
                (markerX() - width / 2f).roundToInt().coerceIn(0, (w.roundToInt() - width).coerceAtLeast(0))
            }
        }
    }
}

/** Grows the node by [px] on every side without changing the size it reports to its parent. */
private fun Modifier.bleed(px: Int): Modifier = layout { measurable, constraints ->
    val width = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
    val height = if (constraints.hasBoundedHeight) constraints.maxHeight else 0
    val p = measurable.measure(Constraints.fixed(width + 2 * px, height + 2 * px))
    layout(width, height) { p.place(-px, -px) }
}

/** Cached geometry for one (values, compare, size, zeroLine) combination. */
private class WaveGeometryCache(
    val runs: List<WaveRun>,
    val dots: List<WavePoint>,
    val compare: List<Path>,
    val zeroY: Float?,
    val baseline: Float,
    val peakY: Float,
    val troughY: Float,
    private val points: Array<WavePoint?>,
    val width: Float,
) {
    /** The last drawn point (trailing nulls are future buckets), so "today" carries the live point. */
    val latestIndex: Int? = points.indexOfLast { it != null }.takeIf { it >= 0 }
    val latest: WavePoint? = latestIndex?.let { points[it] }

    fun pointAt(index: Int): WavePoint? = points.getOrNull(index)

    class WaveRun(val line: Path, val fill: Path?)

    companion object {
        fun build(
            values: List<Long?>,
            compare: List<Long?>?,
            w: Float,
            h: Float,
            padTop: Float,
            padBottom: Float,
            zeroLine: Boolean,
            sparkline: Boolean,
        ): WaveGeometryCache {
            val layout = WaveGeometry.layout(values, w, h, padTop, padBottom, zeroLine, compare.orEmpty())
            val zeroY = layout.zeroY
            val baseline = if (zeroLine && zeroY != null) zeroY else h
            val runs = mutableListOf<WaveRun>()
            val dots = mutableListOf<WavePoint>()
            layout.runs.forEach { run ->
                if (run.size < 2) {
                    dots += run
                    return@forEach
                }
                val line = smoothPath(run, zeroY, h)
                val fill = if (sparkline) {
                    null
                } else {
                    Path().apply {
                        addPath(line)
                        lineTo(run.last().x, baseline)
                        lineTo(run.first().x, baseline)
                        close()
                    }
                }
                runs += WaveRun(line, fill)
            }
            val comparePaths = compare?.let { WaveGeometry.layout(it, w, h, padTop, padBottom, zeroLine, values) }
                ?.runs?.filter { it.size >= 2 }?.map { smoothPath(it, null, h) }.orEmpty()
            val flat = layout.runs.flatten()
            // Points come out in index order, so the n-th present value owns the n-th point.
            val points = arrayOfNulls<WavePoint>(values.size)
            var k = 0
            values.forEachIndexed { i, v -> if (v != null) points[i] = flat[k++] }
            return WaveGeometryCache(
                runs = runs,
                dots = dots,
                compare = comparePaths,
                zeroY = zeroY,
                baseline = baseline,
                peakY = flat.minOfOrNull { it.y } ?: 0f,
                troughY = flat.maxOfOrNull { it.y } ?: h,
                points = points,
                width = w,
            )
        }

        private fun smoothPath(run: List<WavePoint>, zeroY: Float?, h: Float): Path = Path().apply {
            moveTo(run[0].x, run[0].y)
            WaveGeometry.smooth(run, zeroY, 0f, h).forEach { cubicTo(it.c1.x, it.c1.y, it.c2.x, it.c2.y, it.to.x, it.to.y) }
        }
    }
}

/** Brushes, strokes and blur paints for one geometry + palette; built once, reused every frame. */
private class WavePaints(
    g: WaveGeometryCache,
    line: Color,
    below: Color,
    glow: Color,
    variant: Color,
    strokePx: Float,
    density: Float,
) {
    val strokeAbove: Brush = Brush.horizontalGradient(listOf(line.copy(alpha = ChartAlpha.LINE_START), line), 0f, g.width.coerceAtLeast(1f))
    val strokeBelow: Brush = Brush.horizontalGradient(listOf(below.copy(alpha = ChartAlpha.LINE_START), below), 0f, g.width.coerceAtLeast(1f))
    val fillAbove: Brush = easedFade(line, g.peakY, g.baseline)
    val fillBelow: Brush = easedFade(below, g.troughY, g.zeroY ?: g.baseline)
    val stroke = Stroke(strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val ring = Stroke(Dimens.Chart.PickedRing.value * density)
    val zeroDash = PathEffect.dashPathEffect(floatArrayOf(Dimens.Chart.ZeroDash.value * density, Dimens.Chart.DashGap.value * density))
    val guideDash = PathEffect.dashPathEffect(floatArrayOf(Dimens.Chart.Dash.value * density, Dimens.Chart.Dash.value * density))
    val glowAbove = blurPaint(glow, strokePx * 2f, Dimens.Chart.GlowBlur.value * density)
    val glowBelow = blurPaint(below.copy(alpha = ChartAlpha.GLOW_BELOW), strokePx * 2f, Dimens.Chart.GlowBlur.value * density)
    val compareColor = variant.copy(alpha = ChartAlpha.COMPARE)
    val compareStroke = Stroke(
        Dimens.Chart.CompareStroke.value * density,
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(Dimens.Chart.Dash.value * density, Dimens.Chart.DashGap.value * density)),
    )

    private fun easedFade(color: Color, from: Float, to: Float): Brush {
        // Keep the gradient non-degenerate when the curve touches its own baseline.
        val end = if (abs(to - from) < 1f) from + (if (to >= from) 1f else -1f) else to
        return Brush.verticalGradient(
            0f to color.copy(alpha = ChartAlpha.FILL_TOP),
            0.45f to color.copy(alpha = ChartAlpha.FILL_MIDDLE),
            0.8f to color.copy(alpha = ChartAlpha.FILL_LOW),
            1f to color.copy(alpha = 0f),
            startY = from,
            endY = end,
        )
    }

    private fun blurPaint(color: Color, width: Float, radius: Float) = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = width
        strokeCap = android.graphics.Paint.Cap.ROUND
        strokeJoin = android.graphics.Paint.Join.ROUND
        this.color = color.toArgb()
        maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)
    }
}

/** Runs [block] once (no split) or twice, clipped above and below [zeroY]; the flag says which side. */
private inline fun DrawScope.sides(zeroY: Float?, w: Float, h: Float, b: Float, block: DrawScope.(aboveZero: Boolean) -> Unit) {
    if (zeroY == null) {
        block(true)
    } else {
        clipRect(-b, -b, w + b, zeroY) { block(true) }
        clipRect(-b, zeroY, w + b, h + b) { block(false) }
    }
}

private fun colorAt(y: Float, zeroY: Float?, above: Color, below: Color): Color =
    if (zeroY != null && y > zeroY) below else above

