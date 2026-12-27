package com.yehor.finora.designsystem.theme

import android.graphics.BitmapShader
import android.graphics.ComposeShader
import android.graphics.Matrix
import android.graphics.PorterDuff
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/*
 * The backdrop of the second style: soft light behind everything, fixed to the window. A card is glass over it: it draws its
 * own copy of the light at its place in the window, more blurred, so nothing has to be blurred while the screen is drawn.
 */

/** How soft the folds are on the page, in dp. */
internal const val PAGE_BLUR = 18f

/** How soft they are through a card: the page's blur and 30dp of the card's own, `√(18² + 30²)`. */
internal const val GLASS_BLUR = 35f

/** What light falls on the page. Both looks know where they are lit in dp, for a window of any size. */
sealed class FoldLook {

    /** The light as brushes for a window of [size], and the dots over it. The last window is kept: every card asks for it. */
    internal fun paint(size: IntSize, density: Float): FoldPaint =
        last?.takeIf { it.size == size && it.density == density } ?: build(size, density).also { last = it }

    /** What is seen at ([x], [y]) of a window [width] by [height], in dp, without the dots and the grain. */
    internal abstract fun colorAt(x: Float, y: Float, width: Float, height: Float, blur: Float): Color

    internal abstract fun build(size: IntSize, density: Float): FoldPaint

    /** A dot under a finger, at its brightest. */
    protected abstract val lit: Color

    /** A dot in the middle of a wave. */
    protected abstract val wave: Color

    private var last: FoldPaint? = null
}

/** The light of one window, ready to be drawn: nothing is made anew while a screen is drawn. */
internal class FoldPaint(
    val size: IntSize,
    val density: Float,
    val page: List<ShaderBrush>,
    val glass: List<ShaderBrush>,
    val dots: ShaderBrush,
    val lit: Color,
    val wave: Color,
)

/** The dots of the page that are lit under a finger and behind it. Read only while drawing: they change on every frame. */
internal interface TouchGlow {
    /** Every lit dot: its middle in the window, and how lit it is, up to 1. */
    fun forEachLit(draw: (at: Offset, light: Float) -> Unit)

    /** The same for a wave of light on its way over a window of [size], if there is one. */
    fun forEachInWave(size: IntSize, draw: (at: Offset, light: Float) -> Unit)

    /** Sends a wave of light from [at] in the window through the dots. The one before it ends. */
    fun wave(at: Offset)
}

internal val LocalTouchGlow: ProvidableCompositionLocal<TouchGlow?> = staticCompositionLocalOf { null }

/** Dark: silver folds of cloth, turned by [TILT] and lit unevenly. */
internal data object SilkFolds : FoldLook() {
    override val lit = Color.White.copy(alpha = 0.60f)
    override val wave = Color.White.copy(alpha = 0.75f)

    override fun colorAt(x: Float, y: Float, width: Float, height: Float, blur: Float): Color {
        val along = (x - width / 2) * cos(TILT) + (y - height / 2) * sin(TILT)
        return foldStops(blur, width).colorAt(0.5f + along / foldLength(width))
    }

    override fun build(size: IntSize, density: Float): FoldPaint {
        val width = size.width / density
        fun brush(blur: Float): List<ShaderBrush> {
            val center = Offset(size.width / 2f, size.height / 2f)
            val half = Offset(cos(TILT), sin(TILT)) * (foldLength(size.width.toFloat()) / 2)
            val stops = foldStops(blur, width)
            return listOf(ShaderBrush(LinearGradientShader(center - half, center + half, stops.map { it.second }, stops.map { it.first })))
        }
        return FoldPaint(size, density, page = brush(PAGE_BLUR), glass = brush(GLASS_BLUR), dots = dots(size, density, Color.White.copy(alpha = 0.10f)), lit = lit, wave = wave)
    }
}

/** Light: daylight from the top right corner and a cool shade from the left. Soft as it is, so a card sees the same. */
internal data object PearlLight : FoldLook() {
    override val lit = Color.Black.copy(alpha = 0.42f)
    override val wave = Color.Black.copy(alpha = 0.50f)
    private val Page = Color(0xFFDEDEDB)
    private val Light = Color.White.copy(alpha = 0.55f)
    private val Shade = Color(110, 113, 120).copy(alpha = 0.20f)
    private const val LIGHT_X = 1.04f
    private const val LIGHT_RADIUS = 340f
    private const val SHADE_X = -0.14f
    private const val SHADE_Y = 0.76f
    private const val SHADE_RADIUS_X = 325f
    private const val SHADE_RADIUS_Y = 355f

    override fun colorAt(x: Float, y: Float, width: Float, height: Float, blur: Float): Color {
        val light = hypot(x - width * LIGHT_X, y) / LIGHT_RADIUS
        val shade = hypot((x - width * SHADE_X) / SHADE_RADIUS_X, (y - height * SHADE_Y) / SHADE_RADIUS_Y)
        return Shade.fading(shade).compositeOver(Light.fading(light).compositeOver(Page))
    }

    private fun Color.fading(at: Float): Color = copy(alpha = alpha * (1f - at.coerceIn(0f, 1f)))

    override fun build(size: IntSize, density: Float): FoldPaint {
        val light = RadialGradientShader(
            Offset(size.width * LIGHT_X, 0f),
            LIGHT_RADIUS * density,
            listOf(Light, Light.copy(alpha = 0f)),
        )
        // A circle of one, stretched into the ellipse and put in its place.
        val shade = RadialGradientShader(Offset.Zero, 1f, listOf(Shade, Shade.copy(alpha = 0f)))
        shade.setLocalMatrix(
            Matrix().apply {
                setScale(SHADE_RADIUS_X * density, SHADE_RADIUS_Y * density)
                postTranslate(size.width * SHADE_X, size.height * SHADE_Y)
            },
        )
        val page = listOf(ShaderBrush(LinearGradientShader(Offset.Zero, Offset(1f, 0f), listOf(Page, Page))), ShaderBrush(light), ShaderBrush(shade))
        return FoldPaint(size, density, page, glass = page, dots = dots(size, density, Color.Black.copy(alpha = 0.12f)), lit = lit, wave = wave)
    }
}

/** Clockwise from the horizontal. */
private const val TILT = (24 * PI / 180).toFloat()

/** The folds run over this many widths of the window, so its corners are past the last one. */
private fun foldLength(width: Float): Float = 1.9f * width

private val FoldPage = Color(0xFF070708)

/** All folds together: at 1 they were too bright behind the figures on a real phone. */
private const val FOLD_LIGHT = 0.5f

/** The folds before the blur, along their axis. Between two of them the light changes evenly. */
private val FoldRow: List<Pair<Float, Color>> = listOf(
    0.18f to Color.Transparent,
    0.30f to Color(196, 200, 210).copy(alpha = 0.06f),
    0.36f to Color(214, 218, 228).copy(alpha = 0.19f),
    0.41f to Color(120, 124, 132).copy(alpha = 0.05f),
    0.50f to Color(200, 204, 214).copy(alpha = 0.12f),
    0.57f to Color(228, 232, 240).copy(alpha = 0.27f),
    0.63f to Color(120, 124, 132).copy(alpha = 0.06f),
    0.71f to Color(200, 204, 214).copy(alpha = 0.15f),
    0.86f to Color.Transparent,
    // Laid on the page first: over one opaque colour, mixing the results is mixing with premultiplied alpha.
).map { (at, light) -> at to light.copy(alpha = light.alpha * FOLD_LIGHT).compositeOver(FoldPage) }

private const val FOLD_STOPS = 65

/** Points of the blur's bell between two stops: enough for the narrowest fold. */
private const val BLUR_STEPS = 48

/**
 * The folds of a window [width] dp wide, blurred by [blur] dp: opaque colours along the axis, 0..1. The blur is worked out
 * once, on the row of folds: along straight folds it changes nothing.
 */
internal fun foldStops(blur: Float, width: Float): List<Pair<Float, Color>> {
    val sigma = blur / foldLength(width)
    val bell = (-BLUR_STEPS..BLUR_STEPS).map { step ->
        val away = 3f * step / BLUR_STEPS
        away * sigma to exp(-away * away / 2)
    }
    val whole = bell.sumOf { it.second.toDouble() }.toFloat()
    return List(FOLD_STOPS) { index ->
        val at = index / (FOLD_STOPS - 1f)
        var red = 0f
        var green = 0f
        var blue = 0f
        for ((away, weight) in bell) {
            val color = FoldRow.colorAt(at + away)
            red += color.red * weight
            green += color.green * weight
            blue += color.blue * weight
        }
        at to Color(red / whole, green / whole, blue / whole)
    }
}

/** The colour at [at] of a row of stops; past its ends, the last one. */
private fun List<Pair<Float, Color>>.colorAt(at: Float): Color {
    val next = indexOfFirst { it.first >= at }
    if (next == 0) return first().second
    if (next < 0) return last().second
    val (from, start) = this[next - 1]
    val (to, end) = this[next]
    val part = (at - from) / (to - from)
    return Color(
        red = start.red + (end.red - start.red) * part,
        green = start.green + (end.green - start.green) * part,
        blue = start.blue + (end.blue - start.blue) * part,
    )
}

internal const val DOT_STEP = 12f
private const val DOT_RADIUS = 1.2f

/** How much a dot grows under a finger. */
private const val DOT_GROWS = 1.5f

/** A dot in a wave, before it grows and how much. */
private const val WAVE_RADIUS = 1f
private const val WAVE_GROWS = 1.7f

/** The dots are brightest here, as parts of the window, and fade to [DOT_FAR] of that at [DOT_REACH] dp. */
private const val DOT_X = 0.82f
private const val DOT_Y = 0.22f
private const val DOT_FAR = 0.25f
private const val DOT_REACH = 315f

/** The grid of dots as one brush: a tile with one dot, repeated, under a round light. */
private fun dots(size: IntSize, density: Float, color: Color): ShaderBrush {
    val step = DOT_STEP * density
    val side = ceil(step).toInt().coerceAtLeast(1)
    val tile = ImageBitmap(side, side)
    Canvas(tile).drawCircle(Offset(side / 2f, side / 2f), DOT_RADIUS * density, Paint().apply { isAntiAlias = true })
    val grid = BitmapShader(tile.asAndroidBitmap(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    // A tile is whole pixels wide, a step of the grid often is not.
    grid.setLocalMatrix(Matrix().apply { setScale(step / side, step / side) })
    val light = RadialGradientShader(
        Offset(size.width * DOT_X, size.height * DOT_Y),
        DOT_REACH * density,
        listOf(color, color.copy(alpha = color.alpha * DOT_FAR)),
    )
    return ShaderBrush(ComposeShader(grid, light, PorterDuff.Mode.SRC_IN))
}

/**
 * Whether what is drawn here lies on one opaque colour, or on a card, and not on the page: glass shows nothing there, so
 * cards and controls take a plain light fill instead.
 */
internal val LocalOnSheet: ProvidableCompositionLocal<Boolean> = compositionLocalOf { false }

@Composable
private fun FoldLook.rememberPaint(): FoldPaint {
    val window = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current.density
    return remember(this, window, density) { paint(IntSize(window.width.coerceAtLeast(1), window.height.coerceAtLeast(1)), density) }
}

/** The page itself: the light, the dots and the grain. */
@Composable
internal fun Modifier.foldedPage(look: FoldLook): Modifier {
    val paint = look.rememberPaint()
    val grain = rememberGrainAlpha()
    return this then WindowPaintElement(PagePainter(paint, grain, LocalTouchGlow.current))
}

/** Smoked glass over the page: the light behind it, more blurred, under [tint]. Not cut to any shape. */
@Composable
internal fun Modifier.foldedGlass(look: FoldLook, tint: Color): Modifier = this then WindowPaintElement(GlassPainter(look.rememberPaint(), tint))

/** The same with the light [lift] times brighter; [tint] is read only while drawing, so it can change on every frame. */
@Composable
internal fun Modifier.foldedGlass(look: FoldLook, lift: Float, tint: () -> Color): Modifier {
    val paint = look.rememberPaint()
    return this then WindowPaintElement(remember(paint, lift, tint) { LiftedGlassPainter(paint, lift, tint) })
}

/** Paints in the coordinates of the window, [at] being where the painted piece begins. */
private fun interface WindowPainter {
    fun DrawScope.paint(at: Offset)
}

/** The dots of [glow] on the piece of the window that begins at [at]. Of the page only: whatever lies on it covers them. */
private fun DrawScope.drawLitDots(glow: TouchGlow?, paint: FoldPaint, at: Offset) {
    if (glow == null) return
    clipRect(at.x, at.y, at.x + size.width, at.y + size.height) {
        fun draw(dot: Offset, radius: Float, color: Color, light: Float) {
            val here = dot.x + radius > at.x && dot.x - radius < at.x + size.width && dot.y + radius > at.y && dot.y - radius < at.y + size.height
            if (here) drawCircle(color, radius, dot, alpha = light)
        }
        glow.forEachLit { dot, light -> draw(dot, (DOT_RADIUS + DOT_GROWS * light) * paint.density, paint.lit, light) }
        glow.forEachInWave(paint.size) { dot, light -> draw(dot, (WAVE_RADIUS + WAVE_GROWS * light) * paint.density, paint.wave, light) }
    }
}

private data class PagePainter(val paint: FoldPaint, val grain: Float, val glow: TouchGlow?) : WindowPainter {
    override fun DrawScope.paint(at: Offset) {
        paint.page.forEach { drawRect(it, at, size) }
        drawRect(paint.dots, at, size)
        drawLitDots(glow, paint, at)
        drawRect(GrainBrush, at, size, alpha = grain)
    }
}

private data class GlassPainter(val paint: FoldPaint, val tint: Color) : WindowPainter {
    override fun DrawScope.paint(at: Offset) {
        paint.glass.forEach { drawRect(it, at, size) }
        drawRect(tint, at, size)
    }
}

private class LiftedGlassPainter(private val paint: FoldPaint, lift: Float, private val tint: () -> Color) : WindowPainter {
    private val brighter = if (lift == 1f) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(lift, lift, lift, 1f) })

    override fun DrawScope.paint(at: Offset) {
        paint.glass.forEach { drawRect(it, at, size, colorFilter = brighter) }
        drawRect(tint(), at, size)
    }
}

private data class WindowPaintElement(val painter: WindowPainter) : ModifierNodeElement<WindowPaintNode>() {
    override fun create() = WindowPaintNode(painter)

    override fun update(node: WindowPaintNode) {
        node.painter = painter
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "windowPaint"
    }
}

/** Draws [painter] behind the content, and again whenever its place in the window changes. Nothing is composed for that. */
private class WindowPaintNode(var painter: WindowPainter) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    private var at = Offset.Zero

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val now = coordinates.positionInWindow()
        if (now == at) return
        at = now
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        translate(-at.x, -at.y) { with(painter) { paint(at) } }
        drawContent()
    }
}
