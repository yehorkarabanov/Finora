package com.yehor.finora.designsystem.component.button

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.controlSurface
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.hairline
import com.yehor.finora.designsystem.theme.onAccent

/**
 * A row-of-actions item: a 56dp circle (mint when [primary], else surfaceContainer with a hairline)
 * over a two-line `labelMedium` label. Used on the Dashboard and the account screen; give each item
 * `Modifier.weight(1f)` in a Row. One of several on a card is [onCard]: smaller, and only the [primary] one has a circle.
 */
@Composable
fun QuickAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    onCard: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .pressScale(interaction)
            .clip(FinoraShape.xl)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .alpha(if (enabled) 1f else FinoraAlpha.DISABLED)
            // With the 4dp of the card it makes 16 above and below, about what the centred labels leave at the sides.
            .padding(vertical = if (onCard) FinoraSpacing.md else FinoraSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (onCard) FinoraSpacing.xs else FinoraSpacing.sm),
    ) {
        RoundIcon(
            icon,
            if (primary) MaterialTheme.onAccent else scheme.onSurface,
            if (primary || onCard) Modifier else Modifier.controlSurface(CircleShape),
            size = if (onCard) FinoraSize.badge else Dimens.Button.QuickAction,
            container = if (primary) scheme.primaryContainer else Color.Transparent,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
