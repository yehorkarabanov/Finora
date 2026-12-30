package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.theme.FinoraSpacing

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

/** A read-only fact in one line, "Account   Monobank", on a card without icons; the [value] wraps, and at a large text stands under its [label]. */
@Composable
fun FactRow(label: String, value: String, modifier: Modifier = Modifier) {
    val large = isLargeText()
    val inset = modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = FinoraSpacing.lg, vertical = FinoraSpacing.md)
    val name = @Composable { Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    val fact = @Composable { room: Modifier ->
        Text(value, room, MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium, textAlign = if (large) null else TextAlign.End)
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
