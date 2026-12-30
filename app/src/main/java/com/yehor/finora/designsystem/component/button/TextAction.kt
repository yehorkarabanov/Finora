package com.yehor.finora.designsystem.component.button

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.offset
import com.yehor.finora.designsystem.theme.FinoraSpacing

/** The room a [TextAction] has on each side of its text. It is not seen until a press. */
internal val TextActionInnerPadding = FinoraSpacing.lg

/** Takes only the width of the text of a [TextAction], or of a row of them: the text then starts and ends where other text does. */
fun Modifier.trimTextAction(): Modifier = layout { measurable, constraints ->
    val side = TextActionInnerPadding.roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = 0).offset(horizontal = 2 * side))
    layout((placeable.width - 2 * side).coerceAtLeast(0), placeable.height) { placeable.place(-side, 0) }
}

/**
 * Text-only pill action (dialog dismiss/confirm): `primary` text, or `error` when [destructive], with an optional 16dp
 * [icon] before it. [onClickLabel] says more to accessibility services than a short label can.
 * A [quiet] one steps back behind the main button, like "Reset".
 * A 48dp touch target; press scale and ripple are drawn on the visible pill.
 */
@Composable
fun TextAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onClickLabel: String? = null,
    quiet: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val color = if (destructive) scheme.error else if (quiet) scheme.onSurfaceVariant else scheme.primary
    LabelPill(label, color, onClick, modifier, enabled = enabled, icon = icon, onClickLabel = onClickLabel)
}
