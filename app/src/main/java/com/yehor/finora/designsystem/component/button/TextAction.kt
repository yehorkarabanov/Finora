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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import com.yehor.finora.designsystem.icon.IconSize
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape

/**
 * Text-only pill action (dialog dismiss/confirm): `primary` text, or `error` when [destructive], with an optional 16dp
 * [icon] before it. [onClickLabel] says more to accessibility services than a short label can.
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
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val base = if (destructive) scheme.error else scheme.primary
    Box(
        modifier = modifier
            .heightIn(min = FinoraSize.touch)
            .widthIn(min = FinoraSize.touch)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClickLabel = onClickLabel,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        val color = if (enabled) base else base.copy(alpha = FinoraAlpha.DISABLED)
        Row(
            Modifier
                .heightIn(min = FinoraSize.buttonSm)
                .pressScale(interaction)
                .clip(PillShape)
                .indication(interaction, ripple())
                .padding(horizontal = FinoraSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(IconSize.Small))
            Text(label, style = MaterialTheme.typography.labelLarge, color = color)
        }
    }
}
