package com.yehor.finora.designsystem.component.button

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline

/**
 * Outlined pill for the secondary choice next to a [PrimaryButton]: 52dp tall (same as the primary),
 * transparent fill, hairline outline, `onSurface` text. Width comes from [modifier]
 * (`Modifier.fillMaxWidth()`, `Modifier.weight(1f)`); without it the button wraps its label.
 * When disabled the whole pill (outline and text) is dimmed.
 */
@Composable
fun SecondaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .height(52.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
        // The pill takes the width the caller gave the button, and wraps its label otherwise.
        propagateMinConstraints = true,
    ) {
        Box(
            Modifier
                .pressScale(interaction)
                .alpha(if (enabled) 1f else FinoraAlpha.DISABLED)
                .clip(PillShape)
                .border(hairline(MaterialTheme.finance.isDark), PillShape)
                .indication(interaction, ripple())
                .padding(horizontal = FinoraSpacing.xxl),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
