package com.yehor.finora.designsystem.nothing.dots

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalInspectionMode
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** How much a dot grows at most while another colour goes through it. */
private const val SWELL = 0.4f

/**
 * The colour of a drawing of dots. Another one goes through it as a wave, and every dot swells a little on the way. A wave
 * that is still on its way when the next one starts runs on under it, so however fast the colours change, no dot jumps.
 */
internal class DotRecolour(color: Color, private val pace: SweepPace = FinoraMotion.Dots.Appear) {
    private class Wave(val color: Color) {
        val clock = Animatable(0f)
    }

    /** The colour that the last wave left, and the waves over it, the oldest first. */
    private var rest by mutableStateOf(color)
    private var waves by mutableStateOf(emptyList<Wave>())
    private var target = color

    /** Goes to [color]: as a wave that runs in [scope], or, not to [play], at once. */
    fun to(color: Color, scope: CoroutineScope, play: Boolean) {
        if (color == target) return
        target = color
        if (!play) {
            rest = color
            waves = emptyList()
            return
        }
        val wave = Wave(color)
        waves = waves + wave
        scope.launch {
            wave.clock.animateTo(pace.wholeMs.toFloat(), FinoraMotion.dotClock(pace.wholeMs))
            val at = waves.indexOf(wave)
            if (at < 0) return@launch
            rest = color
            waves = waves.drop(at + 1)
        }
    }

    /** The colour of a dot that comes [late] (0..1) in the drawing. Read it only while drawing. */
    fun color(late: Float): Color {
        var color = rest
        for (wave in waves) {
            val light = pace.light(late, wave.clock.value)
            if (light >= 1f) color = wave.color else if (light > 0f) color = lerp(color, wave.color, light)
        }
        return color
    }

    /** How many times larger than at rest it is. Several waves do not add up. */
    fun swell(late: Float): Float {
        var most = 0f
        for (wave in waves) most = maxOf(most, sin(PI.toFloat() * pace.light(late, wave.clock.value)))
        return 1f + SWELL * most
    }
}

/**
 * [color] for the dots of [appear]. It is there at once under reduce motion, in another look, and while the dots are still
 * coming on: a form that has just been opened may only now know its colour. A touch does not end a wave: it holds nothing up, and
 * the next colour is itself a touch.
 */
@Composable
internal fun rememberDotRecolour(color: Color, appear: DotsAppear<*>): DotRecolour {
    val play = !rememberReduceMotion() && !LocalInspectionMode.current
    val scope = rememberCoroutineScope()
    val recolour = remember(LocalFinoraStyle.current) { DotRecolour(color) }
    // Before the frame of the new colour is drawn.
    SideEffect { recolour.to(color, scope, play && appear.isOver) }
    return recolour
}
