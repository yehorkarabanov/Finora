package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.layout.bleed
import com.yehor.finora.designsystem.component.layout.drawnPart
import com.yehor.finora.designsystem.component.layout.trimTarget
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.controlSurface
import com.yehor.finora.designsystem.component.receipt.LocalOnReceipt
import com.yehor.finora.designsystem.icon.IconSize
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape

/** One tap in place of a picker: [glyph] in [tint] and the name of what it chooses. */
class Shortcut(val label: String, val glyph: ImageVector, val tint: Color, val selected: Boolean, val onClick: () -> Unit)

/** Column of one shortcut: its badge and a one-line name. */
private val ShortcutWidth = 68.dp

/**
 * [shortcuts] as round icons with names under a [title], the chosen one with a ring. On a receipt they are chips that scroll
 * past the edge of the paper, without the title and without the chosen one, which the row above names. [more] stands at the end.
 */
@Composable
fun ShortcutRow(title: String, shortcuts: List<Shortcut>, modifier: Modifier = Modifier, more: (@Composable () -> Unit)? = null) {
    if (LocalOnReceipt.current) {
        val offered = shortcuts.filterNot { it.selected }
        if (offered.isEmpty() && more == null) return
        Row(
            modifier
                .padding(bottom = FinoraSpacing.sm)
                .bleed(FinoraSpacing.xl)
                .trimTarget()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = FinoraSpacing.xl),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            offered.forEach { ShortcutChip(it) }
            more?.invoke()
        }
        return
    }
    Column(modifier.fillMaxWidth()) {
        if (shortcuts.isNotEmpty()) {
            Text(
                title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = FinoraSpacing.xs, bottom = FinoraSpacing.sm),
            )
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            shortcuts.forEach { ShortcutTile(it) }
            more?.invoke()
        }
    }
}

@Composable
private fun ShortcutTile(shortcut: Shortcut) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(ShortcutWidth)
            .pressScale(interaction)
            .clip(FinoraShape.lg)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = shortcut.onClick)
            .padding(vertical = FinoraSpacing.sm)
            .semantics(mergeDescendants = true) { selected = shortcut.selected },
    ) {
        val ring = if (shortcut.selected) Modifier.border(FinoraSize.ring, MaterialTheme.colorScheme.primary, CircleShape) else Modifier
        Box(ring.padding(FinoraSpacing.xs)) { RoundIcon(shortcut.glyph, shortcut.tint) }
        Text(
            shortcut.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (shortcut.selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = FinoraSpacing.xs),
        )
    }
}

@Composable
private fun ShortcutChip(shortcut: Shortcut) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .heightIn(min = FinoraSize.touch)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = shortcut.onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .drawnPart()
                .heightIn(min = FinoraSize.pill)
                .pressScale(interaction)
                .clip(PillShape)
                .controlSurface()
                .indication(interaction, ripple())
                .padding(start = FinoraSpacing.sm, end = FinoraSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(shortcut.glyph, contentDescription = null, tint = shortcut.tint, modifier = Modifier.size(IconSize.Small))
            Text(shortcut.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        }
    }
}
