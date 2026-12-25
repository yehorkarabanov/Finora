package com.yehor.finora.designsystem.component.guide

import androidx.annotation.DrawableRes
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
import kotlin.random.Random
import kotlinx.coroutines.delay

/** How Nora looks while she says something. */
enum class NoraMood {
    /** Her usual half smile. */
    CALM,

    /** Eyes a little wider: something worth looking at. */
    ATTENTIVE,

    /** Eyes closed in a smile. */
    HAPPY,

    /** A wink when she appears, then a smile. */
    WINK,
}

/** The drawing's own proportions. */
private const val BASE_WIDTH = 875
private const val BASE_HEIGHT = 1140

/** A part of her face that can change, and where it lies on the drawing. */
private enum class Patch(@DrawableRes val image: Int, val x: Int, val y: Int) {
    EYES_CLOSED(R.drawable.nora_eyes_closed, 401, 393),
    EYES_HAPPY(R.drawable.nora_eyes_happy, 401, 393),
    EYES_WINK(R.drawable.nora_eyes_wink, 625, 393),
    EYES_WIDE(R.drawable.nora_eyes_wide, 414, 267),
    MOUTH_TALK(R.drawable.nora_mouth_talk, 552, 551),
    MOUTH_SMILE(R.drawable.nora_mouth_smile, 524, 533),
    MOUTH_GRIN(R.drawable.nora_mouth_grin, 524, 533),
}

/** The star earring, as parts of the drawing: it catches the light now and then. */
private val Earring = Offset(0.386f, 0.536f)

/** The glint at its brightest, as a part of the drawing's width. */
private const val GLINT = 0.065f

private const val BLINK_MS = 130L
private const val WINK_MS = 1_100L
private const val SYLLABLE_MS = 115L

/** How far a breath lifts her. */
private const val BREATH = 0.008f

/** How far she leans while she breathes, in degrees. */
private const val SWAY = 0.5f

/**
 * Nora, the girl from the app's icon, who hosts the guide. She blinks, breathes and moves her mouth while [speaking];
 * under reduced motion she holds still. A picture only: what she says is text beside her, so screen readers skip her.
 *
 * Give her a width; the height follows. The drawing is cut flat below the shoulders: stand her on something, or let her
 * lower edge fade out with [fades].
 */
@Composable
fun Nora(modifier: Modifier = Modifier, mood: NoraMood = NoraMood.CALM, speaking: Boolean = false, fades: Boolean = false) {
    val reduceMotion = rememberReduceMotion()
    val base = ImageBitmap.imageResource(R.drawable.nora_base)
    val patches = Patch.entries.associateWith { ImageBitmap.imageResource(it.image) }
    val face = rememberFace(mood, speaking, reduceMotion)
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
            .aspectRatio(BASE_WIDTH.toFloat() / BASE_HEIGHT)
            .graphicsLayer {
                val lift = breath?.value ?: 0f
                transformOrigin = TransformOrigin(0.5f, 1f)
                scaleY = 1f + BREATH * lift
                rotationZ = SWAY * (lift - 0.5f)
                // The fade below erases from what is drawn, so it needs a layer of its own.
                if (fades) compositingStrategy = CompositingStrategy.Offscreen
            },
    ) {
        val scale = size.width / BASE_WIDTH
        drawImage(base, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
        face.forEach { patch ->
            val image = patches.getValue(patch)
            drawImage(
                image,
                dstOffset = IntOffset((patch.x * scale).toInt(), (patch.y * scale).toInt()),
                dstSize = IntSize((image.width * scale).toInt(), (image.height * scale).toInt()),
            )
        }
        drawGlint(Offset(Earring.x * size.width, Earring.y * size.height), GLINT * size.width, glint.value, light)
        if (fades) drawRect(LowerEdge, blendMode = BlendMode.DstIn)
    }
}

/** Solid down to her shoulders, gone at the lower edge. */
private val LowerEdge = Brush.verticalGradient(0.92f to Color.Black, 1f to Color.Transparent)

/** What is on her face right now: at most one pair of eyes and one mouth over the drawing's own. */
@Composable
private fun rememberFace(mood: NoraMood, speaking: Boolean, reduceMotion: Boolean): List<Patch> {
    var blinking by remember { mutableStateOf(false) }
    var winking by remember(mood) { mutableStateOf(mood == NoraMood.WINK) }
    var mouthOpen by remember { mutableStateOf(false) }
    LaunchedEffect(reduceMotion) {
        while (!reduceMotion) {
            delay(Random.nextLong(2_200, 5_500))
            blinking = true
            delay(BLINK_MS)
            blinking = false
        }
    }
    LaunchedEffect(mood, reduceMotion) {
        if (winking && !reduceMotion) {
            delay(WINK_MS)
            winking = false
        }
    }
    LaunchedEffect(speaking, reduceMotion) {
        while (speaking && !reduceMotion) {
            mouthOpen = !mouthOpen
            delay(SYLLABLE_MS)
        }
        mouthOpen = false
    }
    val eyes = when {
        mood == NoraMood.HAPPY -> Patch.EYES_HAPPY
        winking -> Patch.EYES_WINK
        blinking -> Patch.EYES_CLOSED
        mood == NoraMood.ATTENTIVE -> Patch.EYES_WIDE
        else -> null
    }
    val smiling = mood == NoraMood.HAPPY || mood == NoraMood.WINK
    val mouth = when {
        smiling && mouthOpen -> Patch.MOUTH_GRIN
        smiling -> Patch.MOUTH_SMILE
        mouthOpen -> Patch.MOUTH_TALK
        else -> null
    }
    return listOfNotNull(eyes, mouth)
}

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

/** The arch behind her in the app's icon, as parts of the drawing: it reaches a little above it. */
private const val ARCH_LEFT = 0.134f
private const val ARCH_RIGHT = 0.946f
private const val ARCH_TOP = -0.032f

/** Above this part of the height she may stand out of the arch (her bun and hair do); below it she is inside. */
private const val STANDS_OUT_ABOVE = 0.7f

/**
 * Nora in the mint arch of the app's icon: her hair stands out of it, the rest is framed by it. For a page of her own.
 * Give it a width or a height; the other follows.
 */
@Composable
fun NoraPortrait(modifier: Modifier = Modifier, mood: NoraMood = NoraMood.CALM, speaking: Boolean = false) {
    val mint = MaterialTheme.colorScheme.primaryContainer
    // The arch is taller than the drawing by what it reaches above it.
    Box(modifier.aspectRatio(BASE_WIDTH / (BASE_HEIGHT * (1f - ARCH_TOP))), Alignment.BottomCenter) {
        Nora(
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
            mood,
            speaking,
        )
    }
}

private fun DrawScope.archPath(): Path {
    val left = size.width * ARCH_LEFT
    val right = size.width * ARCH_RIGHT
    val round = CornerRadius((right - left) / 2)
    val foot = CornerRadius(FinoraRadius.sheet.toPx())
    return Path().apply {
        addRoundRect(RoundRect(left, size.height * ARCH_TOP, right, size.height, round, round, foot, foot))
    }
}

/** Her face in a mint circle, for a row or a card. */
@Composable
fun NoraAvatar(modifier: Modifier = Modifier, size: Dp = FinoraSize.badge) {
    Image(painterResource(R.drawable.nora_avatar), contentDescription = null, modifier.size(size).clip(CircleShape))
}
