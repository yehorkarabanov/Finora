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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.emphasis
import com.yehor.finora.designsystem.theme.onAccent

/** What a [PrimaryButton] is for, and so its colours. */
enum class ButtonTone {
    /** The mint one, or that of the look. */
    Accent,

    /** The error colours, for what cannot be undone. */
    Destructive,

    /** Dark and without the glow, for a mint `primaryContainer` surface, where the usual one would vanish. */
    OnAccent,
}

/**
 * Mint pill CTA with the accent glow shadow; full-width unless [fillWidth] is false (e.g. inside a dialog slot).
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    fillWidth: Boolean = true,
    tone: ButtonTone = ButtonTone.Accent,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        shape = PillShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = when (tone) {
                ButtonTone.Accent -> scheme.primaryContainer
                ButtonTone.Destructive -> scheme.error
                ButtonTone.OnAccent -> MaterialTheme.onAccent
            },
            contentColor = when (tone) {
                ButtonTone.Accent -> MaterialTheme.onAccent
                ButtonTone.Destructive -> scheme.onError
                ButtonTone.OnAccent -> scheme.primaryContainer
            },
        ),
        modifier = modifier
            .pressScale(interaction)
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .heightIn(min = FinoraSize.button)
            .emphasis(
                if (enabled && tone != ButtonTone.OnAccent) Dimens.Button.Glow else 0.dp,
                PillShape,
                color = if (tone == ButtonTone.Destructive) scheme.error else Color.Unspecified,
            ),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}
