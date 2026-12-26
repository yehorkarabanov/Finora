package com.yehor.finora.designsystem.component.display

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FigureLook
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

/** What stands in place of the app while it is locked: an [EmptyState] with a lock, or a padlock of dots under the wordmark. */
@Composable
fun LockNotice(title: String, body: String, actionLabel: String, onAction: () -> Unit) {
    when (LocalFinoraStyle.current.figures) {
        FigureLook.Text -> EmptyState(AppIcons.Lock, title, body, actionLabel = actionLabel, onAction = onAction)
        FigureLook.Dots -> DottedLockNotice(title, body, actionLabel, onAction)
    }
}

@Composable
private fun DottedLockNotice(title: String, body: String, actionLabel: String, onAction: () -> Unit) {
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
            Padlock(Modifier.padding(bottom = FinoraSpacing.xl))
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

@Composable
private fun Padlock(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onBackground
    Canvas(modifier.size(PadlockStep * PadlockRows.first().length, PadlockStep * PadlockRows.size)) {
        val step = PadlockStep.toPx()
        PadlockRows.forEachIndexed { y, row ->
            row.forEachIndexed { x, dot ->
                val lit = dot == '1'
                drawCircle(color, (if (lit) LitRadius else UnlitRadius).toPx(), Offset((x + 0.5f) * step, (y + 0.5f) * step), if (lit) 1f else UNLIT_ALPHA)
            }
        }
    }
}
