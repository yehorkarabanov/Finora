package com.yehor.finora.designsystem.component.guide

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.yehor.finora.R
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraRadius
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.domain.guide.NoraPersonality
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The Nora the user has chosen; every drawing of her below follows it. */
val LocalNoraPersonality = compositionLocalOf { NoraPersonality.CLASSIC }

/*
 * The frame all drawings share, in units: its size, and where the first drawing (875 wide, only head and shoulders) lies
 * in it. The eyelids, the mouth and the earring are given in that drawing's coordinates.
 */
private const val FRAME_WIDTH = 1630
private const val FRAME_HEIGHT = 1300
private const val FRAME_LEFT = 200
private const val FRAME_TOP = 70

/** Closed eyelids and an open mouth, where the first drawing has them. */
private val Eyelids = IntOffset(401, 393)
private val Mouth = IntOffset(552, 551)

/** The star earring: it catches the light now and then. */
private val Earring = Offset(338f, 611f)

/** The glint at its brightest. */
private const val GLINT = 57f

private const val BLINK_MS = 130L
private const val SYLLABLE_MS = 115L

/** How far a breath lifts her. */
private const val BREATH = 0.008f

/** How far she leans while she breathes, in degrees. */
private const val SWAY = 0.5f

/**
 * Nora, the girl from the app's icon, who hosts the guide. She takes a new [pose] without moving her head, breathes, and
 * where the drawing allows it blinks and moves her mouth while [speaking]; under reduced motion she holds still. A
 * picture only: what she says is text beside her, so screen readers skip her.
 *
 * Give her a width; the height follows. The drawing is cut flat at the waist: stand her on something, or let her lower
 * edge fade out with [fades].
 */
@Composable
fun Nora(
    pose: NoraPose,
    modifier: Modifier = Modifier,
    speaking: Boolean = false,
    fades: Boolean = false,
    personality: NoraPersonality = LocalNoraPersonality.current,
) {
    val reduceMotion = rememberReduceMotion()
    val figure = rememberFigure(noraDrawing(personality, pose), reduceMotion)
    val face = rememberFace(speaking, reduceMotion)
    val eyelids = ImageBitmap.imageResource(R.drawable.nora_eyes_closed)
    val mouth = ImageBitmap.imageResource(R.drawable.nora_mouth_talk)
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
            .aspectRatio(FRAME_WIDTH.toFloat() / FRAME_HEIGHT)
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
        // Two halves that add up to one: where both drawings are the same, her head, nothing flickers.
        figure.previous?.takeIf { progress < 1f }?.let { drawFrame(it.image, 1f - progress) }
        drawFrame(current.image, progress, if (progress < 1f) BlendMode.Plus else BlendMode.SrcOver)
        if (progress == 1f) {
            current.drawing.blink?.takeIf { face.blinking }?.let { drawPatch(eyelids, Eyelids + it) }
            current.drawing.talk?.takeIf { face.mouthOpen }?.let { drawPatch(mouth, Mouth + it) }
        }
        val unit = size.width / FRAME_WIDTH
        drawGlint(Offset(Earring.x + FRAME_LEFT, Earring.y + FRAME_TOP) * unit, GLINT * unit, glint.value, light)
        if (fades) drawRect(LowerEdge, blendMode = BlendMode.DstIn)
    }
}

/** A drawing with its picture decoded. */
private class LoadedDrawing(val drawing: NoraDrawing, val image: ImageBitmap)

/** The drawing on show and, while [progress] runs from 0 to 1, the one it replaces. */
private class Figure(first: LoadedDrawing?) {
    var current by mutableStateOf(first)
    var previous by mutableStateOf<LoadedDrawing?>(null)
    val progress = Animatable(1f)
}

/** Decodes away from the main thread: the pose before stays until the new one is ready. */
@Composable
private fun rememberFigure(drawing: NoraDrawing, reduceMotion: Boolean): Figure {
    if (LocalInspectionMode.current) {
        val image = ImageBitmap.imageResource(drawing.image)
        return remember(drawing) { Figure(LoadedDrawing(drawing, image)) }
    }
    val resources = LocalContext.current.resources
    val figure = remember { Figure(null) }
    LaunchedEffect(drawing) {
        if (figure.current?.drawing === drawing) return@LaunchedEffect
        val image = withContext(Dispatchers.IO) { ImageBitmap.imageResource(resources, drawing.image) }
        figure.previous = figure.current
        figure.progress.snapTo(0f)
        figure.current = LoadedDrawing(drawing, image)
        figure.progress.animateTo(1f, if (reduceMotion) FinoraMotion.reducedFade() else FinoraMotion.fade())
        figure.previous = null
    }
    return figure
}

private class Face {
    var blinking by mutableStateOf(false)
    var mouthOpen by mutableStateOf(false)
}

@Composable
private fun rememberFace(speaking: Boolean, reduceMotion: Boolean): Face {
    val face = remember { Face() }
    LaunchedEffect(reduceMotion) {
        while (!reduceMotion) {
            delay(Random.nextLong(2_200, 5_500))
            face.blinking = true
            delay(BLINK_MS)
            face.blinking = false
        }
    }
    LaunchedEffect(speaking, reduceMotion) {
        while (speaking && !reduceMotion) {
            face.mouthOpen = !face.mouthOpen
            delay(SYLLABLE_MS)
        }
        face.mouthOpen = false
    }
    return face
}

private fun DrawScope.drawFrame(image: ImageBitmap, alpha: Float, blendMode: BlendMode = BlendMode.SrcOver) =
    drawImage(image, dstSize = IntSize(size.width.toInt(), size.height.toInt()), alpha = alpha, blendMode = blendMode)

/** [image] at [at] in the first drawing's units. */
private fun DrawScope.drawPatch(image: ImageBitmap, at: IntOffset) {
    val unit = size.width / FRAME_WIDTH
    drawImage(
        image,
        dstOffset = IntOffset(((at.x + FRAME_LEFT) * unit).toInt(), ((at.y + FRAME_TOP) * unit).toInt()),
        dstSize = IntSize((image.width * unit).toInt(), (image.height * unit).toInt()),
    )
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

/** The arch behind her, like the one in the app's icon, in the frame's units: wide enough for both her arms. */
private const val ARCH_LEFT = 40f
private const val ARCH_RIGHT = 1440f

/** The arch ends a little above her lower edge, which tilts as she breathes: no mint may show below her. */
private const val ARCH_BOTTOM = 0.985f

/** Above this part of the height she may stand out of the arch (her bun and a hand do); below it she is inside. */
private const val STANDS_OUT_ABOVE = 0.88f

/** Nora in a mint arch: her hair stands out of it, the rest is framed by it. For a page of her own. */
@Composable
fun NoraPortrait(
    pose: NoraPose,
    modifier: Modifier = Modifier,
    speaking: Boolean = false,
    personality: NoraPersonality = LocalNoraPersonality.current,
) {
    val mint = MaterialTheme.colorScheme.primaryContainer
    Box(modifier.aspectRatio(FRAME_WIDTH.toFloat() / FRAME_HEIGHT), Alignment.BottomCenter) {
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
            speaking,
            personality = personality,
        )
    }
}

private fun DrawScope.archPath(): Path {
    val unit = size.width / FRAME_WIDTH
    val left = ARCH_LEFT * unit
    val right = ARCH_RIGHT * unit
    val round = CornerRadius((right - left) / 2)
    val foot = CornerRadius(FinoraRadius.sheet.toPx())
    return Path().apply { addRoundRect(RoundRect(left, 0f, right, size.height * ARCH_BOTTOM, round, round, foot, foot)) }
}

/** Her face in a mint circle, for a row or a card. */
@Composable
fun NoraAvatar(
    modifier: Modifier = Modifier,
    size: Dp = FinoraSize.badge,
    personality: NoraPersonality = LocalNoraPersonality.current,
) {
    Image(painterResource(noraAvatar(personality)), contentDescription = null, modifier.size(size).clip(CircleShape))
}
