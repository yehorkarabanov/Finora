package com.yehor.finora.designsystem.component.layout

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import com.yehor.finora.designsystem.component.navigation.BarWave
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.LocalTouches
import com.yehor.finora.designsystem.motion.Touches
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.motion.watchDowns
import com.yehor.finora.designsystem.theme.Backdrop
import com.yehor.finora.designsystem.theme.nothing.DOT_STEP
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.nothing.LocalTouchGlow
import com.yehor.finora.designsystem.theme.nothing.TouchGlow
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Around a page and what lies on it: the dots of the page light up under the finger and go out behind it. It only watches
 * the touches, so every control inside works as without it. No dot lights up while not [enabled]. Dots that are lighting up inside are
 * all lit once a finger comes down ([LocalTouches]). Nothing at all in a look with a plain backdrop or with reduced motion.
 */
@Composable
fun TouchGlowArea(enabled: Boolean, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val step = DOT_STEP * density.density
    val light = remember(density) { FollowingLight(scope, LitDots(step, reach = step * REACH_STEPS), density) }
    val shines = LocalFinoraStyle.current.backdrop is Backdrop.Folds && !rememberReduceMotion()
    val touches = remember { Touches() }
    val follows by rememberUpdatedState(enabled)
    // Another screen opened under the finger: its lift will not be seen.
    LaunchedEffect(enabled) { if (!enabled) light.goOut() }
    Box(
        if (shines) Modifier.onGloballyPositioned { light.origin = it.positionInWindow() }.watchDowns(touches::onDown).watchTouches(light) { follows } else Modifier,
        propagateMinConstraints = true,
    ) {
        CompositionLocalProvider(LocalTouchGlow provides light.takeIf { shines }, LocalTouches provides touches.takeIf { shines }, content = content)
    }
}

private fun Modifier.watchTouches(light: FollowingLight, follows: () -> Boolean): Modifier = pointerInput(light) {
    awaitPointerEventScope {
        var following = false
        while (true) {
            // Seen on the way down to the controls, and never consumed.
            val finger = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.pressed && follows() }
            when {
                finger == null -> if (following) light.goOut()
                following -> light.follow(finger.position)
                else -> light.comeOn(finger.position)
            }
            following = finger != null
        }
    }
}

/** How far from the finger dots light up, in steps of the grid: just past a fingertip. */
private const val REACH_STEPS = 4.5f

/** A frame that took longer, after a pause, counts as this. */
private const val LONGEST_FRAME_MS = 50f

/** The dots under the finger, from one frame to the next. It runs only while a dot is still changing. */
internal class FollowingLight(private val scope: CoroutineScope, private val dots: LitDots, private val density: Density) : TouchGlow {
    /** Where the area begins in the window. */
    var origin = Offset.Zero

    private var frame by mutableIntStateOf(0)
    private var running: Job? = null

    override fun forEachLit(draw: (at: Offset, light: Float) -> Unit) {
        // Whoever draws the dots draws them again with the next frame.
        frame
        dots.forEach(draw)
    }

    private var passing by mutableStateOf<BarWave?>(null)
    private var wave: Job? = null

    override fun forEachInWave(size: IntSize, draw: (at: Offset, light: Float) -> Unit) {
        passing?.forEachDot(size, dots.step, draw)
    }

    override fun wave(at: Offset) {
        wave?.cancel()
        wave = scope.launch {
            val next = BarWave(at, density).also { passing = it }
            try {
                next.run()
            } finally {
                if (passing === next) passing = null
            }
        }
    }

    fun comeOn(finger: Offset) {
        dots.put(origin + finger)
        run()
    }

    fun follow(finger: Offset) {
        dots.slide(origin + finger)
        run()
    }

    fun goOut() {
        if (dots.lift()) run()
    }

    private fun run() {
        if (running?.isActive == true) return
        running = scope.launch {
            var last = withFrameNanos { it }
            do {
                val changes = withFrameNanos { now ->
                    val ms = ((now - last) / 1_000_000f).coerceAtMost(LONGEST_FRAME_MS)
                    last = now
                    dots.advance(ms).also { frame++ }
                }
            } while (changes)
        }
    }
}

/** Which dots of a grid [step] px wide are lit by a finger that lights up to [reach] px around it. */
internal class LitDots(val step: Float, private val reach: Float) {
    private val lit = HashMap<Long, Float>()
    private var finger: Offset? = null

    fun put(at: Offset) {
        finger = at
    }

    /** The dots on the way light up at once, however fast the finger goes: no gaps in the trail. */
    fun slide(to: Offset) {
        val from = finger ?: to
        finger = to
        val parts = ceil((to - from).getDistance() / step).toInt().coerceAtLeast(1)
        for (part in 1..parts) around(from + (to - from) * (part / parts.toFloat())) { dot, light -> if (light > (lit[dot] ?: 0f)) lit[dot] = light }
    }

    /** False when no finger was there. */
    fun lift(): Boolean = (finger != null).also { finger = null }

    /** Takes every dot [ms] closer to where it is going; false once all are there. */
    fun advance(ms: Float): Boolean {
        var changes = false
        val wanted = HashMap<Long, Float>()
        finger?.let { at -> around(at) { dot, light -> wanted[dot] = light } }
        for ((dot, light) in wanted) {
            val now = lit[dot] ?: 0f
            if (now >= light) continue
            lit[dot] = minOf(light, now + ms / FinoraMotion.TOUCH_DOT_ON_MS)
            changes = true
        }
        val all = lit.entries.iterator()
        while (all.hasNext()) {
            val entry = all.next()
            val light = wanted[entry.key] ?: 0f
            if (entry.value <= light) continue
            changes = true
            val left = maxOf(light, entry.value - ms / FinoraMotion.TOUCH_DOT_OUT_MS)
            if (left <= 0f) all.remove() else entry.setValue(left)
        }
        return changes
    }

    fun forEach(draw: (at: Offset, light: Float) -> Unit) {
        for ((dot, light) in lit) draw(Offset(((dot shr 32).toInt() + 0.5f) * step, (dot.toInt() + 0.5f) * step), light)
    }

    /** The dots within reach of a finger at [at], and how lit each one is: fully under it, softly less towards the edge. */
    private inline fun around(at: Offset, use: (dot: Long, light: Float) -> Unit) {
        for (column in floor((at.x - reach) / step).toInt()..floor((at.x + reach) / step).toInt()) {
            for (row in floor((at.y - reach) / step).toInt()..floor((at.y + reach) / step).toInt()) {
                val near = 1f - hypot((column + 0.5f) * step - at.x, (row + 0.5f) * step - at.y) / reach
                if (near > 0f) use((column.toLong() shl 32) or (row.toLong() and 0xFFFFFFFFL), near * near * (3f - 2f * near))
            }
        }
    }
}
