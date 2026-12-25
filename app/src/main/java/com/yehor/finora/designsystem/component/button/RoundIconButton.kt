package com.yehor.finora.designsystem.component.button

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.layout.drawnPart
import com.yehor.finora.designsystem.icon.IconSize
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline

/**
 * 40dp circular container-colored icon button (top bars, filters). Disabled, it is dimmed and ignores taps.
 * `contained = false` drops the fill and hairline (bare icon, e.g. an in-row chevron); hit area, ripple and press scale stay.
 */
@Composable
fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contained: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    // 48dp hit area around the 40dp visual circle; press scale and ripple are drawn on the circle.
    Box(
        modifier = modifier
            .size(FinoraSize.touch)
            .alpha(if (enabled) 1f else FinoraAlpha.DISABLED)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .drawnPart()
                .size(VisualCircle)
                .pressScale(interaction)
                .clip(CircleShape)
                .then(
                    if (contained) {
                        Modifier
                            .background(MaterialTheme.colorScheme.surfaceContainer, CircleShape)
                            .border(hairline(MaterialTheme.finance.isDark), CircleShape)
                    } else {
                        Modifier
                    },
                )
                .indication(interaction, ripple()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(IconSize.Medium))
        }
    }
}

/** Visible circle inside the touch target. */
private val VisualCircle = 40.dp
