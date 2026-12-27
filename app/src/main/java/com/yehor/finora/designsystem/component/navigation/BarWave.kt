package com.yehor.finora.designsystem.component.navigation

import androidx.compose.animation.core.animate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.motion.FinoraMotion
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow

/** How wide the ring of light is. */
private val WaveWidth = 46.dp

/** The ring gets this far, as a part of the diagonal of the window. */
private const val WAVE_REACH = 0.85f

/** Weaker light is not seen. */
private const val FAINTEST = 0.03f

/** Light of a backdrop dot [distance] px from the tab at [progress] of the wave, whose ring gets [reach] px far. */
internal fun waveLight(distance: Float, reach: Float, progress: Float, density: Density): Float {
    val left = (1f - progress).coerceIn(0f, 1f)
    val ring = (1f - left.pow(2.2f)) * reach
    val away = (distance - ring) / with(density) { WaveWidth.toPx() }
    return exp(-away * away) * left.pow(1.1f)
}

/** A quiet wave of light from [from] through the dots of the page: the answer to a tap on the tab that is already open. */
internal class BarWave(private val from: Offset, private val density: Density) {
    private var progress by mutableFloatStateOf(0f)

    suspend fun run() = animate(0f, 1f, animationSpec = FinoraMotion.barWave()) { value, _ -> progress = value }

    /** Every dot of a grid [step] px wide that is lit now, in a window of [size]. */
    fun forEachDot(size: IntSize, step: Float, draw: (at: Offset, light: Float) -> Unit) {
        val reach = hypot(size.width.toFloat(), size.height.toFloat()) * WAVE_REACH
        var x = step / 2
        while (x < size.width) {
            var y = step / 2
            while (y < size.height) {
                val light = waveLight(hypot(x - from.x, y - from.y), reach, progress, density)
                if (light >= FAINTEST) draw(Offset(x, y), light)
                y += step
            }
            x += step
        }
    }
}
