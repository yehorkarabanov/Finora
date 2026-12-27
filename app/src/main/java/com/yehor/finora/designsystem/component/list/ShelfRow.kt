package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.yehor.finora.designsystem.component.layout.countTargetAs
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing

/**
 * One row of the details card: round icon, muted [label], [trailing] value at the end; [supporting] is a
 * second line (red when [supportingIsError]); [below] holds extra controls under the row. A control in a 48dp target
 * at the end does not make the row taller.
 */
@Composable
fun ShelfRow(
    icon: @Composable () -> Unit,
    label: String,
    onClick: (() -> Unit)?,
    supporting: String? = null,
    supportingIsError: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {},
    below: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val clickModifier = if (onClick != null) {
        Modifier
            .pressScale(interaction, PressScale.ROW)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
    } else {
        Modifier
    }
    Column(
        Modifier
            .fillMaxWidth()
            .then(clickModifier)
            .padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.md),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = FinoraSize.badge),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
        ) {
            icon()
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Row(
                Modifier.weight(1f).countTargetAs(FinoraSize.badge),
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
                content = trailing,
            )
        }
        if (supporting != null) {
            Text(
                supporting,
                style = MaterialTheme.typography.bodySmall,
                color = if (supportingIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = ShelfContentInset, top = FinoraSpacing.xs),
            )
        }
        below?.invoke()
    }
}

/** The bold value at the end of a [ShelfRow]. */
@Composable
fun RowScope.ShelfValue(text: String, muted: Boolean = false, color: Color? = null) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = color ?: if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.End,
        modifier = Modifier.weight(1f, fill = false),
    )
}

/** Start inset of content under a field row's label: the shelf icon plus the icon ↔ label gap. */
val ShelfContentInset = FinoraSize.badge + FinoraSpacing.md

/** Neutral round icon for the field rows. */
@Composable
fun ShelfIcon(icon: ImageVector) {
    RoundIcon(
        icon,
        MaterialTheme.colorScheme.onSurfaceVariant,
        container = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}
