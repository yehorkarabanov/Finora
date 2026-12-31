package com.yehor.finora.designsystem.nothing.bar

import androidx.compose.animation.core.animate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.theme.Dimens
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow

/** The ring gets this far, as a part of the diagonal of the window. */
private const val WAVE_REACH = 0.85f

/** Weaker light is not seen. */
private const val FAINTEST = 0.03f

/** The ring of the wave at [progress], [reach] px far at the end. One for a whole frame: only [light] is worked out for every dot. */
internal class WaveRing(reach: Float, progress: Float, density: Density) {
    private val left = (1f - progress).coerceIn(0f, 1f)
    private val radius = (1f - left.pow(2.2f)) * reach
    private val strength = left.pow(1.1f)
    private val width = with(density) { Dimens.Navigation.HoldWaveWidth.toPx() }

    /** Light of a backdrop dot [distance] px from the tab. */
    fun light(distance: Float): Float {
        val away = (distance - radius) / width
        return exp(-away * away) * strength
    }
}

/** A quiet wave of light from [from] through the dots of the page: the answer to a tap on the tab that is already open. */
internal class BarWave(private val from: Offset, private val density: Density) {
    private var progress by mutableFloatStateOf(0f)

    suspend fun run() = animate(0f, 1f, animationSpec = FinoraMotion.barWave()) { value, _ -> progress = value }

    /** Every dot of a grid [step] px wide that is lit now, in a window of [size]. */
    fun forEachDot(size: IntSize, step: Float, draw: (at: Offset, light: Float) -> Unit) {
        val ring = WaveRing(hypot(size.width.toFloat(), size.height.toFloat()) * WAVE_REACH, progress, density)
        var x = step / 2
        while (x < size.width) {
            var y = step / 2
            while (y < size.height) {
                val light = ring.light(hypot(x - from.x, y - from.y))
                if (light >= FAINTEST) draw(Offset(x, y), light)
                y += step
            }
            x += step
        }
    }
}
