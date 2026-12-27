package com.yehor.finora.designsystem.component.display

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.ChartLook
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** `Default` for a dialog or a whole screen, `Small` beside a line of text. */
enum class ProgressSize(internal val diameter: Dp, internal val stroke: Dp) {
    Default(DefaultDiameter, DefaultStroke),
    Small(SmallDiameter, SmallStroke),
}

/** Diameter of a spinner that stands on its own. */
private val DefaultDiameter = 40.dp

/** Stroke of a spinner that stands on its own. */
private val DefaultStroke = 3.dp

/** Diameter of a spinner beside text: the size of a small icon. */
private val SmallDiameter = 16.dp

/** Stroke of a spinner beside text. */
private val SmallStroke = 2.dp

/** Endless spinner, or a ring of dots whose light goes round. Pass [description] when no text beside it says what is loading. */
@Composable
fun FinoraProgress(
    modifier: Modifier = Modifier,
    size: ProgressSize = ProgressSize.Default,
    description: String? = null,
) {
    val sized = modifier
        .size(size.diameter)
        .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
    if (LocalFinoraStyle.current.charts == ChartLook.Dots) {
        DotRing(sized)
        return
    }
    val primary = MaterialTheme.colorScheme.primary
    CircularProgressIndicator(
        modifier = sized,
        color = primary,
        trackColor = primary.copy(alpha = FinoraAlpha.SOFT),
        strokeWidth = size.stroke,
    )
}

private const val RING_DOTS = 12

/** Radii, as parts of the diameter. */
private const val RING_RADIUS = 0.435f
private const val RING_DOT = 0.065f

/** How bright [dot] is, [turn] of the way round: the head is full, those behind it fade. */
internal fun ringLight(dot: Int, turn: Float): Float {
    val behind = ((turn * RING_DOTS - dot) % RING_DOTS + RING_DOTS) % RING_DOTS / RING_DOTS
    return 0.14f + 0.86f * (1f - behind).pow(2.2f)
}

/** Stands still with reduced motion. */
@Composable
private fun DotRing(modifier: Modifier) {
    val color = MaterialTheme.colorScheme.onSurface
    val turn = if (rememberReduceMotion() || LocalInspectionMode.current) {
        remember { mutableFloatStateOf(0f) }
    } else {
        rememberInfiniteTransition(label = "ring").animateFloat(0f, 1f, FinoraMotion.ringTurn(), label = "turn")
    }
    Canvas(modifier.progressSemantics()) {
        repeat(RING_DOTS) { dot ->
            val angle = 2 * PI.toFloat() * dot / RING_DOTS - PI.toFloat() / 2
            val at = center + Offset(cos(angle), sin(angle)) * (RING_RADIUS * size.width)
            drawCircle(color, RING_DOT * size.width, at, ringLight(dot, turn.value))
        }
    }
}
