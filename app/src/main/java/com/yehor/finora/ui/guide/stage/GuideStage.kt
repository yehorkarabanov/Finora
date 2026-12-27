package com.yehor.finora.ui.guide.stage

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.yehor.finora.designsystem.component.guide.PhoneFrame
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraRadius
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.mark

/** How much closer the camera comes for [GuideStep.closeUp]. */
private const val CLOSE_UP = 1.35f

/** The marker: about the size of a fingertip on a real phone. */
private val MarkerRadius = 20.dp

/** How far the ring of a tap spreads. */
private val RippleRadius = 38.dp

/** How much smaller the marker is while it is down. */
private const val PRESSED_SCALE = 0.78f

/**
 * The phone of [chapter] with everything that moves on it: the picture itself, the ring around the step's spot, the
 * touch marker and the camera. Sized by [modifier]; [description] is all a screen reader gets.
 */
@Composable
internal fun GuideStage(chapter: GuideChapter, scene: GuideScene, description: String?, modifier: Modifier = Modifier) {
    val step = chapter.steps[scene.step]
    var size by remember { mutableStateOf(IntSize.Zero) }
    val closeUp = step.closeUp
    val zoom by animateFloatAsState(
        if (closeUp != null) CLOSE_UP else 1f,
        animationSpec = scene.unlessStill(FinoraMotion.guideCamera()),
        label = "guideZoom",
    )
    // Where the camera looks, as parts of the drawn screen; its middle while there is nothing to come close to.
    val focus by animateOffsetAsState(
        closeUp?.let { scene.centerOf(it) } ?: Offset(0.5f, 0.5f),
        animationSpec = scene.unlessStill(FinoraMotion.guideCamera()),
        label = "guideFocus",
    )
    PhoneFrame(
        modifier
            .onSizeChanged { size = it }
            // Parts of the app that keep clear of the real status bar must not do so on the drawn phone.
            .consumeWindowInsets(WindowInsets.safeDrawing)
            .graphicsLayer {
                scaleX = zoom
                scaleY = zoom
                // Never past the edge of the phone: it keeps covering the room it had.
                val room = (zoom - 1f) / 2f
                translationX = ((0.5f - focus.x) * zoom).coerceIn(-room, room) * size.width
                translationY = ((0.5f - focus.y) * zoom).coerceIn(-room, room) * size.height
            },
        description = description,
        overlay = { SceneOverlay(scene, step.spotAt(scene.beat)) },
    ) {
        chapter.picture(scene)
    }
}

/** Drawn over the whole screen, status bar included; the scene measures its elements against it. */
@Composable
private fun SceneOverlay(scene: GuideScene, spot: String?) {
    val pulse = rememberInfiniteTransition(label = "guideSpot").animateFloat(0f, 1f, FinoraMotion.guideSpot(), label = "guideSpotPulse")
    val ring = MaterialTheme.mark
    val dot = MaterialTheme.colorScheme.onSurface
    val corner = FinoraRadius.xl
    Canvas(Modifier.fillMaxSize().then(with(scene) { Modifier.sceneRoot() })) {
        val bounds = spot?.let { scene.bounds(it) }
        if (bounds != null) {
            val gap = FinoraSpacing.xs.toPx()
            val phase = if (scene.still) 0f else pulse.value
            drawSpot(bounds.inflate(gap), corner, ring, 1f)
            drawSpot(bounds.inflate(gap + gap * 2 * phase), corner, ring, (1f - phase) * FinoraAlpha.MUTED)
        }
        drawMarker(scene.marker, dot, ring)
    }
}

private fun DrawScope.drawSpot(bounds: Rect, corner: Dp, color: Color, alpha: Float) {
    drawRoundRect(
        color,
        topLeft = bounds.topLeft,
        size = bounds.size,
        cornerRadius = CornerRadius(minOf(bounds.height / 2, corner.toPx())),
        alpha = alpha,
        style = Stroke(FinoraSize.ring.toPx()),
    )
}

private fun DrawScope.drawMarker(marker: GuideMarker, color: Color, ring: Color) {
    val shown = marker.shown.value
    if (shown == 0f) return
    val at = marker.position.value
    val apart = Offset(marker.fingers.value / 2, 0f)
    drawFinger(marker, at - apart, color, ring, shown)
    if (apart != Offset.Zero) drawFinger(marker, at + apart, color, ring, shown)
}

private fun DrawScope.drawFinger(marker: GuideMarker, at: Offset, color: Color, ring: Color, shown: Float) {
    val spread = marker.ripple.value
    val outline = Stroke(FinoraSize.ring.toPx())
    if (spread < 1f) {
        val radius = lerp(MarkerRadius.toPx(), RippleRadius.toPx(), spread)
        drawCircle(ring, radius, at, alpha = (1f - spread) * shown, style = outline)
    }
    val pressed = marker.pressed.value
    val radius = MarkerRadius.toPx() * lerp(1f, PRESSED_SCALE, pressed)
    drawCircle(color, radius, at, alpha = lerp(FinoraAlpha.GRADIENT, FinoraAlpha.SCRIM, pressed) * shown)
    drawCircle(color, radius, at, alpha = FinoraAlpha.MUTED * shown, style = outline)
}
