package com.yehor.finora.designsystem.component.display

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.dots.eased
import com.yehor.finora.designsystem.dots.fromMiddle
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.Touches
import com.yehor.finora.designsystem.motion.playUntilTouch
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.motion.watchDowns
import com.yehor.finora.designsystem.theme.FigureLook
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

/** What stands in place of the app while it is locked: an [EmptyState] with a lock, or a padlock of dots under the wordmark, at [padlock]. */
@Composable
fun LockNotice(title: String, body: String, actionLabel: String, onAction: () -> Unit, padlock: PadlockPlace = remember { PadlockPlace() }) {
    when (LocalFinoraStyle.current.figures) {
        FigureLook.Text -> EmptyState(AppIcons.Lock, title, body, actionLabel = actionLabel, onAction = onAction)
        FigureLook.Dots -> DottedLockNotice(title, body, actionLabel, onAction, padlock)
    }
}

@Composable
private fun DottedLockNotice(title: String, body: String, actionLabel: String, onAction: () -> Unit, padlock: PadlockPlace) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(FinoraSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Wordmark()
        // Scrolls only where large text does not fit; the button under it always stays in reach.
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = FinoraSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm, Alignment.CenterVertically),
        ) {
            Padlock(
                Modifier.padding(bottom = FinoraSpacing.xl).onGloballyPositioned { padlock.at = it.positionOnScreen() + it.size.center.toOffset() },
            )
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                color = scheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(body, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        PrimaryButton(actionLabel, onAction)
    }
}

/** 1 is a lit dot. */
private val PadlockRows = listOf(
    "00011111000", "00110001100", "01100000110", "01000000010", "01000000010", "11111111111", "11111111111",
    "11111011111", "11110001111", "11111011111", "11111011111", "11111111111", "11111111111",
)
/** Between the middles of two dots of the padlock. */
private val PadlockStep = 9.dp
/** A lit dot nearly touches its neighbours. */
private val LitRadius = 3.7.dp
/** The rest of the grid shows through faintly. */
private val UnlitRadius = 1.5.dp
private const val UNLIT_ALPHA = 0.12f

/** The last row of the shackle. */
private const val SHACKLE_ROWS = 5
private const val MIDDLE_COLUMN = 5
private const val MIDDLE_ROW = 6

/** How far the shackle goes up, and how far a dot flies for every one between it and the middle, dp. */
private const val SHACKLE_LIFT = 18f
private const val SCATTER = 9f

@Composable
private fun Padlock(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onBackground
    Canvas(modifier.size(PadlockStep * PadlockRows.first().length, PadlockStep * PadlockRows.size)) {
        drawPadlock(color, center, 0f)
    }
}

/** Where a dot of the padlock is while it opens, dp from its place, how large and how bright. */
internal data class PadlockDot(val right: Float, val up: Float, val scale: Float, val alpha: Float)

/** The dot at [row] and [column], [ms] after the padlock was opened: the shackle goes up, then the dots fly apart, the middle first. */
internal fun openingPadlock(row: Int, column: Int, ms: Float): PadlockDot = with(FinoraMotion.Dots) {
    val lift = if (row < SHACKLE_ROWS) SHACKLE_LIFT * eased(ms, SHACKLE_MS) else 0f
    val gone = eased(ms - SCATTER_FROM_MS - SCATTER_STEP_MS * fromMiddle(column, row, MIDDLE_COLUMN, MIDDLE_ROW), SCATTER_MS)
    PadlockDot((column - MIDDLE_COLUMN) * SCATTER * gone, lift - (row - MIDDLE_ROW) * SCATTER * gone, 1f - gone / 2, 1f - gone)
}

private fun DrawScope.drawPadlock(color: Color, middle: Offset, ms: Float) {
    val step = PadlockStep.toPx()
    val corner = middle - Offset(PadlockRows.first().length * step / 2, PadlockRows.size * step / 2)
    PadlockRows.forEachIndexed { row, dots ->
        dots.forEachIndexed { column, dot ->
            val lit = dot == '1'
            val now = openingPadlock(row, column, ms)
            val at = corner + Offset((column + 0.5f) * step + now.right * density, (row + 0.5f) * step - now.up * density)
            drawCircle(color, (if (lit) LitRadius else UnlitRadius).toPx() * now.scale, at, (if (lit) 1f else UNLIT_ALPHA) * now.alpha)
        }
    }
}

/** Where the padlock of a [LockNotice] is on the screen: [OpeningPadlock] goes on from there. */
@Stable
class PadlockPlace {
    /** Its middle; null while there is none to open. */
    internal var at by mutableStateOf<Offset?>(null)
}

/**
 * The padlock that was at [place], opening over the app once the lock is gone: put it over the content, and only while
 * nothing is locked. It takes no touches, and the first one ends it. Nothing in a look without a padlock or with reduced motion.
 */
@Composable
fun OpeningPadlock(place: PadlockPlace) {
    if (place.at == null) return
    val color = MaterialTheme.colorScheme.onBackground
    val still = rememberReduceMotion() || LocalInspectionMode.current
    val clock = remember { Animatable(0f) }
    val touches = remember { Touches() }
    LaunchedEffect(Unit) {
        val wholeMs = FinoraMotion.Dots.UNLOCK_MS
        if (!still) clock.playUntilTouch(wholeMs.toFloat(), FinoraMotion.dotClock(wholeMs), touches)
        place.at = null
    }
    if (still) return
    var origin by remember { mutableStateOf(Offset.Zero) }
    Canvas(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionOnScreen() }.watchDowns(touches::onDown)) {
        place.at?.let { drawPadlock(color, it - origin, clock.value) }
    }
}
