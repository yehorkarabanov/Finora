package com.yehor.finora.designsystem.nothing.dots

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalInspectionMode
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.LocalInSight
import com.yehor.finora.designsystem.motion.LocalTouches
import com.yehor.finora.designsystem.motion.playUntilTouch
import com.yehor.finora.designsystem.motion.rememberReduceMotion

/** How lit a dot is, [ms] after the start, that comes [late] (0..1) in the drawing. */
internal fun SweepPace.light(late: Float, ms: Float): Float = eased(ms - late * (wholeMs - lightMs), lightMs)

/** How far a dot is turned on when it [was] lit before and is lit [now]: what stays as it was does not move. */
internal fun turning(was: Boolean, now: Boolean, light: Float): Float = when {
    was && now -> 1f
    now -> light
    was -> 1f - light
    else -> 0f
}

/** A drawing of dots on its way from what was seen, [before], to [shown]. [before] is null when nothing was. */
internal class DotsAppear<T : Any>(val before: T?, val shown: T, val pace: SweepPace, val still: Boolean) {
    val clock = Animatable(0f)

    /** All of it is lit. */
    val isOver: Boolean get() = still || clock.value >= pace.wholeMs

    /** How lit a dot is that comes [late] (0..1) in the drawing. Read it only while drawing. */
    fun light(late: Float): Float = if (isOver) 1f else pace.light(late, clock.value)
}

/** What was drawn last: its hash outlives the drawing, so that it does not play again when it comes back. */
private class SeenDots(var hash: Int?) {
    var value: Any? = null
}

/**
 * Lights up [shown] when it is seen for the first time and when it changes; not on scrolling or coming back, nor when it
 * does not [play]. What is not in sight yet ([LocalInSight]) waits. A touch ends it.
 */
@Composable
internal fun <T : Any> rememberDotsAppear(shown: T, play: Boolean = true, pace: SweepPace = FinoraMotion.Dots.Appear): DotsAppear<T> {
    val instant = !play || rememberReduceMotion() || LocalInspectionMode.current
    val touches = LocalTouches.current
    val seen = rememberSaveable(saver = Saver({ it.hash }, { SeenDots(it) })) { SeenDots(null) }
    val appear = remember(shown) {
        @Suppress("UNCHECKED_CAST") // Only this call writes it.
        DotsAppear(seen.value as T?, shown, pace, still = instant || seen.hash == shown.hashCode()).also {
            seen.value = shown
            seen.hash = shown.hashCode()
        }
    }
    val inSight = LocalInSight.current
    LaunchedEffect(appear, inSight) {
        if (inSight && !appear.isOver) appear.clock.playUntilTouch(pace.wholeMs.toFloat(), FinoraMotion.dotClock(pace.wholeMs), touches)
    }
    return appear
}
