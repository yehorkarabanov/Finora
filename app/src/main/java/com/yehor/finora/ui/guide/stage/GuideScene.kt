package com.yehor.finora.ui.guide.stage

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.snap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** Time for a step's picture to arrive before anything moves in it. */
private const val SETTLE_MS = 700L

/** How long the finished picture stays before the step plays again. */
private const val REPLAY_MS = 4_000L

/** How long the marker stays down for a tap, and for a long press. */
private const val TAP_MS = 90L
private const val HOLD_MS = 750L

/** The picture's answer to a tap: the pause before the next beat. */
private const val ANSWER_MS = 260L

/** An element that has not come into the picture by then is skipped rather than waited for. */
private const val ANCHOR_WAIT_MS = 1_500L
private const val ANCHOR_POLL_MS = 50L

/**
 * Where a chapter's picture is: the [step] the reader is on and the [beat] within it. A chapter draws its phone as a
 * function of these two only, so any moment can be shown at once: going back, replaying, reduced motion and tests all
 * just set them.
 *
 * Elements the marker touches are marked with [anchor].
 */
@Stable
internal class GuideScene(step: Int = 0, beat: Int = 0) {
    var step by mutableIntStateOf(step)
        private set
    var beat by mutableIntStateOf(beat)
        private set

    /** The picture shows its moments at once: reduced motion, or a test. */
    var still by mutableStateOf(false)
        internal set

    internal val marker = GuideMarker()

    /** Every place of an element that is on the screen: a tab bar, for one, is there twice while one tab covers another. */
    private val anchors = mutableStateMapOf<String, List<LayoutCoordinates>>()

    /** A state, so that whoever asks for [bounds] before the first layout asks again after it. */
    private var screen by mutableStateOf<LayoutCoordinates?>(null)

    /** True once [beat] beats of [step] are over, and in every later step. */
    fun reached(step: Int, beat: Int = 0): Boolean = this.step > step || (this.step == step && this.beat >= beat)

    /** True while the reader is on [step] and at least [beat] of its beats are over. */
    fun during(step: Int, beat: Int = 0): Boolean = this.step == step && this.beat >= beat

    /**
     * How many beats of [step] are over: none before it and, as with [reached], all of them in every later step. A picture
     * counts with this rather than with [beat]: what a step closes is still drawn in the next one, where [beat] is 0 again.
     */
    fun beatsOver(step: Int): Int = if (this.step > step) Int.MAX_VALUE else if (this.step == step) beat else 0

    /** What is on the display when every beat of [step] after the first [after] types one more character of [text]. */
    fun typedKeys(text: String, step: Int, after: Int = 0): String = text.take((beatsOver(step) - after).coerceAtLeast(0))

    /** Marks an element the marker or the camera can go to. */
    fun Modifier.anchor(name: String): Modifier = onGloballyPositioned { place ->
        val known = anchors[name].orEmpty()
        if (known.lastOrNull() !== place) anchors[name] = known.filter { it.isAttached && it !== place } + place
    }

    internal fun Modifier.sceneRoot(): Modifier = onGloballyPositioned { screen = it }

    /** The bounds of [name] on the drawn screen, in its pixels; null while it is not there. */
    internal fun bounds(name: String): Rect? {
        val root = screen?.takeIf { it.isAttached } ?: return null
        val element = anchors[name]?.lastOrNull { it.isAttached } ?: return null
        return root.localBoundingBoxOf(element, clipBounds = false)
    }

    /** The middle of [name] as parts of the screen's width and height; null while it is not there. */
    internal fun centerOf(name: String): Offset? {
        val center = bounds(name)?.center ?: return null
        val size = screen?.size ?: return null
        return Offset(center.x / size.width, center.y / size.height)
    }

    /**
     * How far the finger has dragged across [anchor] since it went down, in parts of its width. For a picture that moves
     * with the finger; once the beat is over it has to stay there on its own.
     */
    fun dragged(anchor: String): Float = marker.dragged / (bounds(anchor)?.width ?: return 0f)

    /** How many times further apart the two fingers of a pinch are than when they went down; 1 without one. */
    val pinched: Float get() = marker.pinched

    internal fun show(step: Int, beat: Int) {
        this.step = step
        this.beat = beat
    }

    internal suspend fun play(step: Int, beats: List<Beat>) {
        show(step, 0)
        marker.hide()
        if (beats.isEmpty()) return
        delay(SETTLE_MS)
        while (true) {
            for (beat in beats) {
                perform(beat)
                this.beat++
            }
            delay(ANSWER_MS)
            marker.hide()
            delay(REPLAY_MS)
            show(step, 0)
            delay(SETTLE_MS)
        }
    }

    private suspend fun perform(beat: Beat) {
        when (beat) {
            is Beat.Wait -> {
                marker.hide()
                delay(beat.ms)
            }
            is Beat.Tap -> {
                val at = awaitPoint(beat.anchor, beat.x, beat.y) ?: return
                marker.moveTo(at)
                marker.press()
                delay(if (beat.hold) HOLD_MS else TAP_MS)
                if (!beat.stay) marker.release()
            }
            is Beat.Swipe -> {
                val from = awaitPoint(beat.anchor, beat.fromX, beat.y) ?: return
                val to = awaitPoint(beat.anchor, beat.toX, beat.toY) ?: return
                marker.moveTo(from)
                marker.press()
                marker.drag(to)
                marker.release()
            }
            is Beat.Pinch -> {
                val middle = awaitPoint(beat.anchor, 0.5f, 0.5f) ?: return
                val width = bounds(beat.anchor)?.width ?: return
                marker.moveTo(middle, fingers = width * beat.from)
                marker.press()
                marker.pinch(width * beat.to)
                marker.release()
            }
        }
    }

    private suspend fun awaitPoint(anchor: String, x: Float, y: Float): Offset? {
        // The element may still be sliding in after the beat before: aim at where it comes to rest.
        delay(ANSWER_MS)
        val bounds = withTimeoutOrNull(ANCHOR_WAIT_MS) {
            var last = bounds(anchor)
            while (true) {
                delay(ANCHOR_POLL_MS)
                val now = bounds(anchor)
                if (now != null && now == last) break
                last = now
            }
            last
        } ?: return null
        return Offset(bounds.left + bounds.width * x, bounds.top + bounds.height * y)
    }
}

/** [spec], or no time at all when the scene is still. The same for whatever comes, goes or gives way to something else. */
internal fun <T> GuideScene.unlessStill(spec: AnimationSpec<T>): AnimationSpec<T> = if (still) snap() else spec

internal fun GuideScene.unlessStill(enter: EnterTransition): EnterTransition = if (still) EnterTransition.None else enter

internal fun GuideScene.unlessStill(exit: ExitTransition): ExitTransition = if (still) ExitTransition.None else exit

internal fun GuideScene.unlessStill(change: ContentTransform): ContentTransform =
    if (still) ContentTransform(EnterTransition.None, ExitTransition.None, sizeTransform = null) else change

/** The dot that stands for the reader's finger. */
@Stable
internal class GuideMarker {
    val position = Animatable(Offset.Zero, Offset.VectorConverter)

    /** 0 up, 1 down on the screen. */
    val pressed = Animatable(0f)

    /** 0 gone, 1 there. */
    val shown = Animatable(0f)

    /** Grows from 0 to 1 after each release: the ring that spreads from the tapped place. */
    val ripple = Animatable(1f)

    /** The room between two fingers that pinch, half of it on each side of [position]; 0 for one finger. */
    val fingers = Animatable(0f)
    private var placed = false
    private var dragFrom by mutableStateOf<Float?>(null)
    private var pinchFrom by mutableStateOf<Float?>(null)

    /** Sideways way of the drag so far. It stays after the release, until the finger goes elsewhere. */
    val dragged: Float get() = dragFrom?.let { position.value.x - it } ?: 0f

    /** How many times [fingers] has grown in the pinch so far; stays as [dragged] does. */
    val pinched: Float get() = pinchFrom?.let { fingers.value / it } ?: 1f

    suspend fun moveTo(target: Offset, fingers: Float = 0f) {
        lift()
        this.fingers.snapTo(fingers)
        if (!placed || shown.value == 0f) {
            position.snapTo(target)
            placed = true
            shown.animateTo(1f, FinoraMotion.fade())
        } else {
            position.animateTo(target, FinoraMotion.guidePointer())
        }
    }

    suspend fun press() {
        pressed.animateTo(1f, FinoraMotion.guidePress())
        ripple.snapTo(0f)
    }

    suspend fun release() {
        pressed.animateTo(0f, FinoraMotion.guidePress())
        ripple.animateTo(1f, FinoraMotion.fade())
    }

    suspend fun drag(target: Offset) {
        dragFrom = position.value.x
        position.animateTo(target, FinoraMotion.guideDrag())
    }

    suspend fun pinch(target: Float) {
        pinchFrom = fingers.value
        fingers.animateTo(target, FinoraMotion.guideDrag())
    }

    suspend fun hide() {
        if (shown.value > 0f) shown.animateTo(0f, FinoraMotion.reducedFade())
        // It may have been left down by a drag the reader did not wait for.
        pressed.snapTo(0f)
        lift()
    }

    private fun lift() {
        dragFrom = null
        pinchFrom = null
    }
}

/** Plays [beats] of [step] in a scene that lives as long as the chapter does. */
@Composable
internal fun rememberGuideScene(chapter: GuideChapter, step: Int): GuideScene {
    val scene = remember(chapter) { GuideScene(step) }
    val reduceMotion = rememberReduceMotion()
    LaunchedEffect(scene, step, reduceMotion) {
        val beats = chapter.steps[step].beats
        scene.still = reduceMotion
        if (reduceMotion) scene.show(step, beats.size) else scene.play(step, beats)
    }
    return scene
}
