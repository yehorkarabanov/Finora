package com.yehor.finora.designsystem.chart

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import com.yehor.finora.designsystem.component.display.labelDot
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.nothing.dots.PartedLine
import com.yehor.finora.designsystem.theme.hasDots
import com.yehor.finora.designsystem.theme.nothing.Dots

/**
 * One of the parts of a whole that are told apart by shades of one colour. It has its [shade] at rest and its whole [color]
 * once it is picked; a [ring] is what belongs to none of the others.
 */
@Immutable
data class ShadedPart(val key: Any, val weight: Double, val color: Color, val shade: Color, val ring: Boolean = false)

/** Which part of a whole is picked, by its key: its row and its place on the line light up together, the others turn grey. */
@Stable
class PartPick(picked: Any? = null) {
    var key: Any? by mutableStateOf(picked)
        private set

    fun pick(key: Any?) {
        this.key = key
    }

    /** Picks [key], or nothing when it was picked. */
    fun toggle(key: Any) = pick(if (this.key == key) null else key)
}

/** Null in a look without dots: there is no line to pick from. */
@Composable
fun rememberPartPick(): PartPick? = if (hasDots()) remember { PartPick() } else null

/** Up to three shades begin with the colour itself. */
private val FewShades = listOf(listOf(1f), listOf(1f, 0.5f), listOf(1f, 0.7f, 0.45f))

/** More of them begin a little beyond it, towards the ink, come to it after [OWN_AT] of the way and then fade to [LAST_SHADE]. */
private const val BEYOND = 0.35f
private const val OWN_AT = 0.35f
private const val LAST_SHADE = 0.45f

/** The shade of number [at] of [count] parts that all have [color]. */
internal fun shadeOf(color: Color, at: Int, count: Int, ink: Color): Color {
    FewShades.getOrNull(count - 1)?.let { return color.copy(alpha = it[at]) }
    val way = at / (count - 1f)
    return if (way < OWN_AT) {
        lerp(color, ink, BEYOND * (1f - way / OWN_AT))
    } else {
        color.copy(alpha = 1f - (way - OWN_AT) / (1f - OWN_AT) * (1f - LAST_SHADE))
    }
}

/** [colors] with those that several parts share in shades, in their order; a colour of its own stays as it is. */
internal fun shades(colors: List<Color>, ink: Color): List<Color> {
    val counts = colors.groupingBy { it }.eachCount()
    val met = mutableMapOf<Color, Int>()
    return colors.map { color ->
        val at = met.getOrDefault(color, 0)
        met[color] = at + 1
        shadeOf(color, at, counts.getValue(color), ink)
    }
}

/** [parts] on one line of dots with a gap between them. A tap picks the nearest part, a finger along the line the one under it. Silent: the rows say it. */
@Composable
fun PickPartsLine(parts: List<ShadedPart>, pick: PartPick, modifier: Modifier = Modifier) = PartedLine(parts, pick, modifier)

/** How far [part] is lit as the picked one, 0..1. */
@Composable
internal fun PartPick.lit(part: ShadedPart): State<Float> = turned(key == part.key)

/** How far [part] is grey because another one is picked, 0..1. */
@Composable
internal fun PartPick.quiet(part: ShadedPart): State<Float> = turned(key != null && key != part.key)

@Composable
private fun turned(on: Boolean): State<Float> = animateFloatAsState(
    if (on) 1f else 0f,
    if (rememberReduceMotion()) snap() else FinoraMotion.dotClock(FinoraMotion.Dots.Pick.wholeMs),
    label = "part",
)

/** What a part is drawn with, [lit] and [quiet] so far. */
internal fun ShadedPart.shown(lit: Float, quiet: Float, rest: Color): Color = lerp(lerp(shade, color, lit), rest, quiet)

/** The dots of the parts that are not picked. */
@Composable
internal fun restingDot(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = Dots.Line.REST)

/** The dot of [part] before a text in [style] in its row: the same as its dots on the line. */
@Composable
fun Modifier.partDot(part: ShadedPart, pick: PartPick, style: TextStyle): Modifier {
    val lit by pick.lit(part)
    val quiet by pick.quiet(part)
    return labelDot(part.shown(lit, quiet, restingDot()), style, ring = part.ring)
}

/** A tap beside the rows and the line of a card lets go of what is picked. */
fun Modifier.letsGo(pick: PartPick?): Modifier = if (pick == null) this else pointerInput(pick) { detectTapGestures { pick.pick(null) } }
