package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.nothing.receipt.LocalOnReceipt
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize

/**
 * A read-only labelled value: [RoundIcon] in `onSurfaceVariant`, then a `bodySmall` [label] over a `bodyLarge`
 * [value] that wraps in full (never ellipsized). Read as one node by screen readers. No padding of its own:
 * the caller insets it ([ListRowInset] inside a [GroupedCard]).
 */
@Composable
fun DetailRow(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
    ) {
        RoundIcon(icon, MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                value,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * A read-only fact in one line, "Account   Monobank", on a card without icons or on a receipt; the [value] wraps, and at a large
 * text stands under its [label]. An [icon] before the label is only for a fact that asks to look at it.
 */
@Composable
fun FactRow(label: String, value: String, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val large = isLargeText()
    // A receipt has margins of its own.
    val onReceipt = LocalOnReceipt.current
    val inset = modifier.fillMaxWidth().semantics(mergeDescendants = true) {}
        .padding(horizontal = if (onReceipt) 0.dp else FinoraSpacing.lg, vertical = if (onReceipt) FinoraSpacing.sm else FinoraSpacing.md)
    val word = @Composable { Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    val name = @Composable {
        if (icon == null) {
            word()
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(IconSize.Small))
                word()
            }
        }
    }
    val fact = @Composable { room: Modifier ->
        val style = if (onReceipt) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium
        Text(value, room, MaterialTheme.colorScheme.onSurface, style = style, textAlign = if (large) null else TextAlign.End)
    }
    if (large) {
        Column(inset) {
            name()
            fact(Modifier)
        }
    } else {
        Row(inset, Arrangement.spacedBy(FinoraSpacing.md)) {
            name()
            fact(Modifier.weight(1f))
        }
    }
}
