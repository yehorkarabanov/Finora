package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.layout.drawnPart
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline

/**
 * An amount that a tap opens for editing: a 36dp pill in a 48dp target. While it is the one being edited ([selected]) it
 * has a `primary` ring and a soft fill. [onClickLabel] says what the tap does.
 */
@Composable
fun AmountPill(
    amount: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onClickLabel: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .heightIn(min = FinoraSize.touch)
            .widthIn(min = FinoraSize.touch)
            .semantics { this.selected = selected }
            .clickable(interactionSource = interaction, indication = null, onClickLabel = onClickLabel, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .drawnPart()
                .heightIn(min = FinoraSize.buttonSm)
                .pressScale(interaction)
                .clip(PillShape)
                .background(if (selected) scheme.primary.copy(alpha = FinoraAlpha.SOFT) else scheme.surfaceContainerHighest)
                .then(
                    if (selected) Modifier.border(FinoraSize.ring, scheme.primary, PillShape)
                    else Modifier.border(hairline(MaterialTheme.finance.isDark), PillShape),
                )
                .indication(interaction, ripple())
                .padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.xs),
            contentAlignment = Alignment.Center,
        ) {
            AmountText(amount, AmountSmallStyle, scheme.onSurface, animate = false)
        }
    }
}
