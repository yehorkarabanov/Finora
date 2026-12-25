package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import com.yehor.finora.designsystem.component.layout.drawnPart
import com.yehor.finora.designsystem.icon.IconSize
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline

/**
 * A compact pill button: a 32dp visible pill inside a 48dp touch target.
 * [label] is optional; with `label = null` and an [icon] it is the icon-only pill, and the caller sets
 * `contentDescription` through [modifier] (`Modifier.semantics { contentDescription = ... }`).
 * Press scale and ripple are drawn on the visible pill, not on the touch target.
 * Either [label] or [icon] must be set.
 */
@Composable
fun SmallPill(
    label: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .heightIn(min = FinoraSize.touch)
            .widthIn(min = FinoraSize.touch)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .drawnPart()
                .heightIn(min = FinoraSize.pill)
                .pressScale(interaction)
                .clip(PillShape)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .border(hairline(MaterialTheme.finance.isDark), PillShape)
                .indication(interaction, ripple())
                .padding(horizontal = FinoraSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (label != null) {
                Text(label, style = AmountSmallStyle, color = MaterialTheme.colorScheme.onSurface)
            }
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(IconSize.Small))
            }
        }
    }
}
