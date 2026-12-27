package com.yehor.finora.designsystem.motion

import androidx.compose.animation.core.animate
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.FinoraStyle
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.hypot
import kotlin.math.max

/** How far the holes are from each other. */
private val HoleStep = 15.dp

/** A full hole, in parts of the step: a little over half of a square's diagonal, so that nothing is left between four of them. */
private const val HOLE_FULL = 0.74f

/** The new look has this long to come; after it the picture of the old one is of no use. */
private const val LOOK_ARRIVES_MS = 1_000L

/** Radius in px of the hole at [distance] from the finger, [farthest] being the most distant corner. */
internal fun holeRadius(elapsedMs: Float, distance: Float, farthest: Float, step: Float): Float {
    val starts = if (farthest <= 0f) 0f else FinoraMotion.LOOK_REACH_MS * (distance / farthest).coerceAtMost(1f)
    val open = ((elapsedMs - starts) / FinoraMotion.LOOK_HOLE_MS).coerceIn(0f, 1f)
    return FinoraMotion.EaseOut.transform(open) * HOLE_FULL * step
}

/** Keeps a picture of the old look over the new one and opens it from a finger. The app below it is live all the time. */
@Stable
class LookChange internal constructor(private val scope: CoroutineScope, private val layer: GraphicsLayer) {
    internal var reduceMotion = false
    internal var place = Offset.Zero

    /** The old look, while there is something of it to see. */
    internal var picture: ImageBitmap? by mutableStateOf(null)
        private set

    private var recording by mutableStateOf(false)
    private var elapsedMs by mutableFloatStateOf(0f)
    private var from = Offset.Zero
    private var running: Job? = null
    private var pending: (() -> Unit)? = null

    /** A picture that waits for the new look: until that is there, the app itself is on the screen. */
    private var taken: Taken? = null
    private var recorded: FinoraStyle? = null

    /** Makes [change], which draws the app anew, and lets the new look spread from [from], a place in the root. */
    fun start(from: Offset, change: () -> Unit) {
        interrupt()
        if (reduceMotion) {
            picture = null
            return change()
        }
        pending = change
        running = scope.launch {
            val image = picture()
            if (image != null) {
                val next = Taken(image, recorded, from - place)
                taken = next
                makeChange()
                // The choice goes through the store and comes back, unless the look stays: a light system, then light.
                withTimeoutOrNull(LOOK_ARRIVES_MS) { next.uncovered.await() }
                // Asked for again: a slow phone draws the new look for so long that the time runs out although it is there.
                if (next.uncovered.isCompleted) spread()
                taken = null
            } else {
                makeChange()
            }
            picture = null
        }
    }

    /** Before the first frame of [look] is drawn. */
    internal fun onLook(look: FinoraStyle) {
        val next = taken?.takeIf { it.look !== look } ?: return
        taken = null
        from = next.from
        elapsedMs = 0f
        picture = next.image
        next.uncovered.complete(Unit)
    }

    /** Ends at once what is going on; a change that was asked for is still made. */
    internal fun stop() {
        interrupt()
        picture = null
    }

    private fun interrupt() {
        running?.cancel()
        running = null
        taken = null
        recording = false
        makeChange()
    }

    private fun makeChange() {
        val change = pending
        pending = null
        change?.invoke()
    }

    private suspend fun spread() {
        withFrameNanos {}
        animate(0f, FinoraMotion.LOOK_REACH_MS + FinoraMotion.LOOK_HOLE_MS, animationSpec = FinoraMotion.lookSpread()) { value, _ -> elapsedMs = value }
    }

    /** What is on the screen now, with what is left of an older look; null if it cannot be taken. */
    private suspend fun picture(): ImageBitmap? {
        recording = true
        // The frame that begins with the first is drawn when the second begins.
        repeat(2) { withFrameNanos {} }
        return try {
            layer.toImageBitmap()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        } finally {
            recording = false
        }
    }

    internal fun draw(scope: ContentDrawScope, look: FinoraStyle) = with(scope) {
        // Before the recording: inside of it this scope asks itself for the density, without end.
        val step = HoleStep.toPx()
        if (recording) {
            recorded = look
            layer.record {
                this@with.drawContent()
                drawOld(step)
            }
            drawLayer(layer)
        } else {
            drawContent()
            drawOld(step)
        }
    }

    private fun DrawScope.drawOld(step: Float) {
        val old = picture ?: return
        // A picture of another size is of a screen that was turned.
        if (old.width != size.width.toInt() || old.height != size.height.toInt()) return
        val farthest = hypot(max(from.x, size.width - from.x), max(from.y, size.height - from.y))
        drawIntoCanvas { canvas ->
            canvas.saveLayer(size.toRect(), Paint())
            drawImage(old)
            var y = 0f
            while (y < size.height + step) {
                var x = 0f
                while (x < size.width + step) {
                    val radius = holeRadius(elapsedMs, hypot(x - from.x, y - from.y), farthest, step)
                    if (radius > 0f) drawCircle(Color.Black, radius, Offset(x, y), blendMode = BlendMode.Clear)
                    x += step
                }
                y += step
            }
            canvas.restore()
        }
    }

    private class Taken(val image: ImageBitmap, val look: FinoraStyle?, val from: Offset) {
        val uncovered = CompletableDeferred<Unit>()
    }
}

/** For what changes the look of the whole app; null where nothing keeps the old one. */
val LocalLookChange: ProvidableCompositionLocal<LookChange?> = staticCompositionLocalOf { null }

/**
 * Around the whole app, inside its theme: a change made through [LocalLookChange] spreads from the finger. Any other
 * change of the theme, such as the system turning dark, is there at once.
 */
@Composable
fun LookChangeHost(content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val change = remember(scope, layer) { LookChange(scope, layer) }
    val reduceMotion = rememberReduceMotion()
    val look = LocalFinoraStyle.current
    SideEffect {
        change.reduceMotion = reduceMotion
        change.onLook(look)
    }
    DisposableEffect(change) { onDispose { change.stop() } }
    CompositionLocalProvider(LocalLookChange provides change) {
        Box(
            Modifier
                .onGloballyPositioned { change.place = it.positionInRoot() }
                .drawWithContent { change.draw(this, look) },
            propagateMinConstraints = true,
        ) { content() }
    }
}
