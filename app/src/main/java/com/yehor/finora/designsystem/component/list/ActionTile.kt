package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.yehor.finora.designsystem.component.display.CountBadge
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline

/**
 * A tappable tile: [icon] on a round primary badge above a [label] of up to two lines, on a hairline-bordered
 * `surfaceContainer` card. Press scale and ripple are drawn on the tile itself. A [badge] counts what waits there.
 */
@Composable
fun ActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** How many things wait there; 0 shows nothing. [badgeDescription] says what they are to a screen reader. */
    badge: Int = 0,
    badgeDescription: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = FinoraShape.lg
    Column(
        modifier = modifier
            .pressScale(interaction)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer, shape)
            .border(hairline(MaterialTheme.finance.isDark), shape)
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClick = onClick)
            .padding(vertical = FinoraSpacing.md, horizontal = FinoraSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
    ) {
        Box(Modifier.semantics { if (badge > 0 && badgeDescription != null) contentDescription = badgeDescription }) {
            RoundIcon(icon, MaterialTheme.colorScheme.primary)
            CountBadge(badge, Modifier.align(Alignment.TopEnd).offset(x = FinoraSpacing.sm, y = -FinoraSpacing.xs).clearAndSetSemantics {})
        }
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
