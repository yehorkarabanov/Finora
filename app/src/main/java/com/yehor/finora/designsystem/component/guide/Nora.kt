package com.yehor.finora.designsystem.component.guide

import android.content.res.Resources
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.nothing.dots.DotArch
import com.yehor.finora.designsystem.theme.Corners
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hasDots
import com.yehor.finora.domain.guide.NoraPersonality
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The Nora the user has chosen; every drawing of her below follows it. */
val LocalNoraPersonality = compositionLocalOf { NoraPersonality.CLASSIC }

/** The frame all drawings share, in their own pixels. Every place on her below is given in these. */
private val Frame = Rect(0f, 0f, 1141f, 910f)

/** Where the patches of a drawing belong: the strip's cells on her mouth, the closed eyelids on her eyes. */
private val MouthCell = IntSize(184, 136)
private val MouthAt = IntOffset(484, 396)
private val EyesAt = Offset(410f, 290f)

/** The star earring: it catches the light now and then. */
private val Earring = Offset(377f, 477f)

/** The glint at its brightest. */
private const val GLINT = 40f

private const val BLINK_MS = 130L

/** One blink in so many is a double one, and for so long her eyes are open in between. */
private const val DOUBLE_BLINK_ONE_IN = 6
private const val DOUBLE_BLINK_GAP_MS = 110L

/** How far a breath lifts her. */
private const val BREATH = 0.008f

/** How far she leans while she breathes, in degrees. */
private const val SWAY = 0.5f

/**
 * Nora, the girl from the app's icon, who hosts the guide. She takes a new [pose] without moving her head, breathes,
 * blinks and moves her mouth to the words said with her [voice]; under reduced motion she holds still. A picture only:
 * what she says is text beside her, so screen readers skip her.
 *
 * Give her a width; the height follows. The drawing is cut flat at the waist: stand her on something, or let her lower
 * edge fade out with [fades].
 */
@Composable
fun Nora(
    pose: NoraPose,
    modifier: Modifier = Modifier,
    voice: NoraVoice? = null,
    fades: Boolean = false,
    personality: NoraPersonality = LocalNoraPersonality.current,
) {
    val reduceMotion = rememberReduceMotion()
    val figure = rememberFigure(noraDrawing(personality, pose), reduceMotion)
    val eyesClosed = rememberBlinking(reduceMotion)
    val glint = remember { Animatable(0f) }
    LaunchedEffect(reduceMotion) {
        while (!reduceMotion) {
            delay(Random.nextLong(2_500, 7_000))
            glint.animateTo(1f, FinoraMotion.noraGlint())
            glint.animateTo(0f, FinoraMotion.noraGlint())
        }
    }
    val breath = if (reduceMotion) {
        null
    } else {
        rememberInfiniteTransition(label = "nora").animateFloat(0f, 1f, FinoraMotion.noraBreath(), label = "noraBreath")
    }
    val light = MaterialTheme.colorScheme.primaryContainer
    Canvas(
        modifier
            .aspectRatio(Frame.width / Frame.height)
            .graphicsLayer {
                val lift = breath?.value ?: 0f
                transformOrigin = TransformOrigin(0.5f, 1f)
                scaleY = 1f + BREATH * lift
                rotationZ = SWAY * (lift - 0.5f)
                // The dissolve and the fade work on what is drawn here, not on what is behind her.
                compositingStrategy = CompositingStrategy.Offscreen
            },
    ) {
        val current = figure.current ?: return@Canvas
        val progress = figure.progress.value
        val mouth = voice?.mouth
        val blinks = eyesClosed.value
        scale(size.width / Frame.width, pivot = Offset.Zero) {
            // Two shares that add up to one: where both drawings are the same, her head, nothing flickers.
            figure.previous?.takeIf { progress < 1f }?.let { drawShare(1f - progress) { drawHer(it, mouth, blinks) } }
            drawShare(progress) { drawHer(current, mouth, blinks) }
            drawGlint(Earring, GLINT, glint.value, light)
        }
        if (fades) drawRect(LowerEdge, blendMode = BlendMode.DstIn)
    }
}

/** A drawing with its pictures decoded. They are swapped together, so a mouth is never drawn on another drawing's face. */
private class LoadedDrawing(val drawing: NoraDrawing, resources: Resources) {
    val image = ImageBitmap.imageResource(resources, drawing.image)
    val mouth = drawing.mouth?.let { ImageBitmap.imageResource(resources, it) }
    val eyes = drawing.eyes?.let { ImageBitmap.imageResource(resources, it) }
}

/** The drawing on show and, while [progress] runs from 0 to 1, the one it replaces. */
private class Figure(first: LoadedDrawing?) {
    var current by mutableStateOf(first)
    var previous by mutableStateOf<LoadedDrawing?>(null)
    val progress = Animatable(1f)
}

/** Decodes away from the main thread: the pose before stays until the new one is ready. */
@Composable
private fun rememberFigure(drawing: NoraDrawing, reduceMotion: Boolean): Figure {
    val resources = LocalContext.current.resources
    if (LocalInspectionMode.current) return remember(drawing) { Figure(LoadedDrawing(drawing, resources)) }
    val figure = remember { Figure(null) }
    LaunchedEffect(drawing) {
        if (figure.current?.drawing === drawing) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) { LoadedDrawing(drawing, resources) }
        figure.previous = figure.current
        figure.progress.snapTo(0f)
        figure.current = loaded
        figure.progress.animateTo(1f, if (reduceMotion) FinoraMotion.reducedFade() else FinoraMotion.fade())
        figure.previous = null
    }
    return figure
}

/** Whether her eyes are closed: for a moment, at irregular times. */
@Composable
private fun rememberBlinking(reduceMotion: Boolean): State<Boolean> = produceState(false, reduceMotion) {
    while (!reduceMotion) {
        delay(Random.nextLong(2_200, 5_500))
        repeat(if (Random.nextInt(DOUBLE_BLINK_ONE_IN) == 0) 2 else 1) {
            value = true
            delay(BLINK_MS)
            value = false
            delay(DOUBLE_BLINK_GAP_MS)
        }
    }
}

/** Adds [share] of what [draw] draws, as one picture: a patch that faded by itself would let the face under it through. */
private fun DrawScope.drawShare(share: Float, draw: () -> Unit) {
    if (share == 1f) return draw()
    val paint = Paint().apply {
        alpha = share
        blendMode = BlendMode.Plus
    }
    drawIntoCanvas { it.withSaveLayer(Frame, paint) { draw() } }
}

/** The drawing and its patches, pixel on pixel: whatever scales them scales them as one, so no seam can show. */
private fun DrawScope.drawHer(her: LoadedDrawing, mouth: NoraMouth?, blinks: Boolean) {
    drawImage(her.image)
    if (blinks) her.eyes?.let { drawImage(it, EyesAt) }
    if (mouth == null || her.mouth == null) return
    drawImage(her.mouth, srcOffset = IntOffset(mouth.ordinal * MouthCell.width, 0), srcSize = MouthCell, dstOffset = MouthAt)
}

/** Solid down to her waist, gone at the lower edge. */
private val LowerEdge = Brush.verticalGradient(0.9f to Color.Black, 1f to Color.Transparent)

/** A four-pointed star of light, [strength] 0 to 1. */
private fun DrawScope.drawGlint(center: Offset, reach: Float, strength: Float, color: Color) {
    if (strength <= 0f) return
    val halo = Brush.radialGradient(0f to color, 1f to Color.Transparent, center = center, radius = reach)
    drawCircle(halo, reach, center, alpha = strength * FinoraAlpha.MUTED)
    val long = reach * strength
    val waist = long * 0.09f
    val star = Path().apply {
        moveTo(center.x, center.y - long)
        quadraticTo(center.x + waist, center.y - waist, center.x + long * 0.7f, center.y)
        quadraticTo(center.x + waist, center.y + waist, center.x, center.y + long)
        quadraticTo(center.x - waist, center.y + waist, center.x - long * 0.7f, center.y)
        quadraticTo(center.x - waist, center.y - waist, center.x, center.y - long)
        close()
    }
    drawPath(star, color, alpha = strength)
}

/** The arch of dots behind her: a little narrower than she is, and higher than her head. */
private const val DOTS_WIDTH = 0.92f

/** The height of that arch, as a part of hers. */
private const val DOTS_HEIGHT = 1.08f

/**
 * [Nora] in front of an arch of dots with a red sun behind her head. In a look without dots she stands there alone. Both fade
 * out below as one, or the dots would show through her; when she [stands] on a card right under her, they end at its edge.
 */
@Composable
fun NoraAtArch(
    pose: NoraPose,
    modifier: Modifier = Modifier,
    voice: NoraVoice? = null,
    stands: Boolean = false,
    personality: NoraPersonality = LocalNoraPersonality.current,
) {
    if (!hasDots()) {
        Nora(pose, modifier, voice, personality = personality)
        return
    }
    val edge = if (stands) {
        Modifier
    } else {
        Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            drawRect(LowerEdge, blendMode = BlendMode.DstIn)
        }
    }
    Box(modifier.aspectRatio(Frame.width / (Frame.height * DOTS_HEIGHT)).then(edge), Alignment.BottomCenter) {
        DotArch(Modifier.fillMaxHeight().fillMaxWidth(DOTS_WIDTH))
        Nora(pose, Modifier.fillMaxWidth(), voice, personality = personality)
    }
}

/** The arch behind her, like the one in the app's icon: wide enough for both her arms. */
private const val ARCH_LEFT = 28f
private const val ARCH_RIGHT = 1008f

/** The arch ends a little above her lower edge, which tilts as she breathes: no mint may show below her. */
private const val ARCH_BOTTOM = 0.985f

/** Above this part of the height she may stand out of the arch (her bun and a hand do); below it she is inside. */
private const val STANDS_OUT_ABOVE = 0.88f

/**
 * Nora in a mint arch: her hair stands out of it, the rest is framed by it. For a page of her own. In a look with dots it is
 * [NoraAtArch].
 */
@Composable
fun NoraPortrait(
    pose: NoraPose,
    modifier: Modifier = Modifier,
    voice: NoraVoice? = null,
    personality: NoraPersonality = LocalNoraPersonality.current,
) {
    if (hasDots()) {
        NoraAtArch(pose, modifier, voice, personality = personality)
        return
    }
    val mint = MaterialTheme.colorScheme.primaryContainer
    Box(modifier.aspectRatio(Frame.width / Frame.height), Alignment.BottomCenter) {
        Nora(
            pose,
            Modifier
                .fillMaxWidth()
                .drawWithContent {
                    val arch = archPath()
                    drawPath(arch, mint)
                    val above = Path().apply {
                        addRect(Rect(-size.width, -size.height, size.width * 2, size.height * STANDS_OUT_ABOVE))
                    }
                    clipPath(Path().apply { op(arch, above, PathOperation.Union) }) { this@drawWithContent.drawContent() }
                },
            voice,
            personality = personality,
        )
    }
}

private fun DrawScope.archPath(): Path {
    val unit = size.width / Frame.width
    val left = ARCH_LEFT * unit
    val right = ARCH_RIGHT * unit
    val round = CornerRadius((right - left) / 2)
    val foot = CornerRadius(Corners.sheet.toPx())
    return Path().apply { addRoundRect(RoundRect(left, 0f, right, size.height * ARCH_BOTTOM, round, round, foot, foot)) }
}

/** Her whole head in a circle, for a row or a card: mint, or in a look with dots light in either theme, as her hair is dark. */
@Composable
fun NoraAvatar(
    modifier: Modifier = Modifier,
    size: Dp = FinoraSize.badge,
    personality: NoraPersonality = LocalNoraPersonality.current,
) {
    val scheme = MaterialTheme.colorScheme
    val behind = if (hasDots() && !MaterialTheme.finance.isDark) scheme.surfaceContainerHighest else scheme.primaryContainer
    Image(painterResource(noraAvatar(personality)), contentDescription = null, modifier.size(size).clip(CircleShape).background(behind))
}
