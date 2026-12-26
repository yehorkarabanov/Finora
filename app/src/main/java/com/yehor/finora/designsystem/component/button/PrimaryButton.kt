package com.yehor.finora.designsystem.component.button

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.onAccent

/**
 * Mint pill CTA with the accent glow shadow; full-width unless [fillWidth] is false (e.g. inside a dialog slot).
 * [destructive] switches to the error colors for irreversible actions.
 * [inverted] is the dark pill (`onAccent` fill, `primaryContainer` text, no glow) for a mint
 * `primaryContainer` surface where the normal mint fill would vanish; it ignores [destructive].
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    fillWidth: Boolean = true,
    inverted: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        shape = PillShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = when {
                inverted -> MaterialTheme.onAccent
                destructive -> scheme.error
                else -> scheme.primaryContainer
            },
            contentColor = when {
                inverted -> scheme.primaryContainer
                destructive -> scheme.onError
                else -> MaterialTheme.onAccent
            },
        ),
        modifier = modifier
            .pressScale(interaction)
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .heightIn(min = FinoraSize.button)
            .shadow(
                if (enabled && !inverted) GlowElevation else 0.dp,
                PillShape,
                spotColor = if (destructive && !inverted) scheme.error else LocalFinoraStyle.current.palette.glow,
            ),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** Depth of the mint glow under the button. */
private val GlowElevation = 8.dp
