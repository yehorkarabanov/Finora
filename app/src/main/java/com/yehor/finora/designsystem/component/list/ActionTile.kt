package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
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
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline

/**
 * A tappable tile: [icon] on a round primary badge above a [label] of up to two lines, on a hairline-bordered
 * `surfaceContainer` card. Press scale and ripple are drawn on the tile itself. A [badge] counts what waits there.
 *
 * With [selected] set the tile is one option of a choice (`Role.RadioButton`): the selected one has a primary tint and
 * ring, the others a neutral icon. Its label is smaller, so three options fit a 320dp wide phone. Put the options in one `selectableGroup`.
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
    selected: Boolean? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val shape = FinoraShape.lg
    Column(
        modifier = modifier
            .pressScale(interaction)
            .clip(shape)
            .background(scheme.surfaceContainer, shape)
            .then(if (selected == true) Modifier.background(scheme.primary.copy(alpha = FinoraAlpha.SOFT), shape) else Modifier)
            .border(if (selected == true) BorderStroke(FinoraSize.ring, scheme.primary) else hairline(MaterialTheme.finance.isDark), shape)
            .then(
                if (selected == null) {
                    Modifier.clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClick = onClick)
                } else {
                    Modifier.selectable(selected, interaction, ripple(), role = Role.RadioButton, onClick = onClick)
                },
            )
            .padding(vertical = FinoraSpacing.md, horizontal = if (selected == null) FinoraSpacing.sm else FinoraSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
    ) {
        Box(Modifier.semantics { if (badge > 0 && badgeDescription != null) contentDescription = badgeDescription }) {
            RoundIcon(icon, if (selected == false) scheme.onSurfaceVariant else scheme.primary)
            CountBadge(badge, Modifier.align(Alignment.TopEnd).offset(x = FinoraSpacing.sm, y = -FinoraSpacing.xs).clearAndSetSemantics {})
        }
        Text(
            label,
            style = if (selected == null) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium,
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
