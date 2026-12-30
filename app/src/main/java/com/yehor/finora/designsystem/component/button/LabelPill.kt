package com.yehor.finora.designsystem.component.button

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import com.yehor.finora.designsystem.component.layout.drawnPart
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.PillShape

/**
 * The body of the small text buttons: a 36dp pill in a 48dp target, an optional 16dp [icon] before the [label], both in
 * [color]. Press scale and ripple are drawn on the visible pill.
 */
@Composable
internal fun LabelPill(
    label: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = Color.Transparent,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onClickLabel: String? = null,
    /** The pill fills the width it is given, for buttons side by side. */
    wide: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val content = if (enabled) color else color.copy(alpha = FinoraAlpha.DISABLED)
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
        Row(
            Modifier
                .drawnPart()
                .then(if (wide) Modifier.fillMaxWidth() else Modifier)
                .heightIn(min = FinoraSize.buttonSm)
                .pressScale(interaction)
                .clip(PillShape)
                .background(container)
                .indication(interaction, ripple())
                .padding(horizontal = FinoraSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(IconSize.Small))
            Text(label, style = MaterialTheme.typography.labelLarge, color = content)
        }
    }
}
