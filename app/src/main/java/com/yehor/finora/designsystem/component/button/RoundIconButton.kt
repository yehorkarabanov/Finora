package com.yehor.finora.designsystem.component.button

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
import com.yehor.finora.designsystem.component.layout.drawnPart
import com.yehor.finora.designsystem.component.list.controlSurface
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.IconSize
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
    /** For a button on a pill or a card, whose own fill would hide the usual one. */
    raised: Boolean = false,
    /** Beside a [PrimaryButton], as high as it is. */
    large: Boolean = false,
    /** In the colour of secondary text: an arrow that only opens something. */
    quiet: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    // 48dp hit area around the 40dp visual circle; press scale and ripple are drawn on the circle.
    Box(
        modifier = modifier
            .size(if (large) FinoraSize.button else FinoraSize.touch)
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
                .size(if (large) FinoraSize.button else Dimens.Button.RoundIconButton)
                .pressScale(interaction)
                .clip(CircleShape)
                .then(
                    if (contained) Modifier.controlSurface(CircleShape, chosen = raised) else Modifier,
                )
                .indication(interaction, ripple()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription, tint = MaterialTheme.colorScheme.run { if (quiet) onSurfaceVariant else onSurface }, modifier = Modifier.size(IconSize.Medium))
        }
    }
}
