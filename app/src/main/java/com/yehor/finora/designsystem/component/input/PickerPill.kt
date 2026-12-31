package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.yehor.finora.designsystem.component.list.controlSurface
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.PillShape

/** What a [PickerPill] needs beside its label: the padding and the arrow. */
val PickerPillRoom = FinoraSpacing.lg + FinoraSpacing.xs + IconSize.Medium + FinoraSpacing.md

/**
 * Opens a choice and names what is chosen, on a pill as high as a [SegmentedPill], to stand beside one. It takes the width it
 * is given and cuts a longer [label]. [active] when it is not the usual choice.
 */
@Composable
fun PickerPill(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, active: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val touch = remember { MutableInteractionSource() }
    Row(
        modifier
            .fillMaxWidth()
            .pressScale(touch)
            .clip(PillShape)
            .controlSurface(color = scheme.surfaceContainerLow, chosen = active, oneOf = true)
            .semantics { selected = active }
            .clickable(touch, ripple(), role = Role.Button, onClick = onClick)
            .heightIn(min = FinoraSize.touch)
            .padding(start = FinoraSpacing.lg, end = FinoraSpacing.md),
        Arrangement.spacedBy(FinoraSpacing.xs),
        Alignment.CenterVertically,
    ) {
        Text(
            label,
            Modifier.weight(1f),
            style = MaterialTheme.typography.labelLarge,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(AppIcons.Dropdown, contentDescription = null, Modifier.size(IconSize.Medium), tint = scheme.onSurfaceVariant)
    }
}
