package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import com.yehor.finora.designsystem.component.display.FinoraBadge
import com.yehor.finora.designsystem.component.input.RemovableChip
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing

/** One removable value shown in a [ChipsRow]; [color] null is the neutral chip. */
data class RowChip(
    val label: String,
    val removeLabel: String,
    val onRemove: () -> Unit,
    val color: Color? = null,
)

/** How many chips to draw and how many go into the "+N" badge. */
internal fun chipsOverflow(count: Int, maxChips: Int): Pair<Int, Int> {
    val shown = count.coerceAtMost(maxChips).coerceAtLeast(0)
    return shown to (count - shown).coerceAtLeast(0)
}

/**
 * The row's stateDescription: the labels joined with ", ", or null with no chips (the visible empty text is read
 * already, so repeating it as the state would make TalkBack say it twice).
 */
internal fun chipsStateDescription(labels: List<String>): String? =
    labels.takeIf { it.isNotEmpty() }?.joinToString(", ")

/**
 * Labelled filter row: [icon] disc, [title], then [emptyText] or the [chips] (at most [maxChips], the rest as a
 * "+N" badge) and an optional [supporting] line, with a trailing chevron. Tapping the row calls [onClick]; each chip
 * removes itself. [enabled] = false ignores row and chip taps without dimming.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipsRow(
    icon: ImageVector,
    title: String,
    emptyText: String,
    chips: List<RowChip>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    maxChips: Int = 6,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val (shown, overflow) = chipsOverflow(chips.size, maxChips)
    val state = chipsStateDescription(chips.map { it.label })
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = FinoraSize.row)
            .pressScale(interaction)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = { if (enabled) onClick() },
            )
            .semantics { if (state != null) stateDescription = state }
            .padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
    ) {
        RoundIcon(icon, tint = scheme.onSurfaceVariant, container = scheme.surfaceContainerHighest)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            if (chips.isEmpty()) {
                Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    chips.take(shown).forEach { chip ->
                        RemovableChip(
                            label = chip.label,
                            onRemove = { if (enabled) chip.onRemove() },
                            removeLabel = chip.removeLabel,
                            color = chip.color,
                        )
                    }
                    if (overflow > 0) FinoraBadge("+$overflow")
                }
            }
            if (supporting != null) {
                Text(supporting, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
        Icon(AppIcons.Next, contentDescription = null, tint = scheme.onSurfaceVariant)
    }
}
