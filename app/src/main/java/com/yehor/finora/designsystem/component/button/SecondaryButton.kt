package com.yehor.finora.designsystem.component.button

import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import com.yehor.finora.designsystem.component.list.controlSurface
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.hairline

/**
 * Outlined pill for the secondary choice next to a [PrimaryButton]: 52dp tall (same as the primary),
 * transparent fill with a hairline outline, or a glass pill, `onSurface` text. Width comes from [modifier]
 * (`Modifier.fillMaxWidth()`, `Modifier.weight(1f)`); without it the button wraps its label.
 * [icon] is a decorative `primary` glyph before the label. A [destructive] one is in the error colour.
 * When disabled the whole pill (outline and text) is dimmed.
 */
@Composable
fun SecondaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    destructive: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .heightIn(min = FinoraSize.button)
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
        Row(
            Modifier
                .pressScale(interaction)
                .alpha(if (enabled) 1f else FinoraAlpha.DISABLED)
                .clip(PillShape)
                .controlSurface(color = Color.Transparent)
                .indication(interaction, ripple())
                .padding(horizontal = FinoraSpacing.xxl),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = if (destructive) scheme.error else scheme.primary, modifier = Modifier.size(IconSize.Small))
            }
            Text(label, style = MaterialTheme.typography.labelLarge, color = if (destructive) scheme.error else scheme.onSurface)
        }
    }
}
