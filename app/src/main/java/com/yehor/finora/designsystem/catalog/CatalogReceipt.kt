package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.receipt.ReceiptPaper

/** What the details of an operation are printed on, in the look that has a receipt. */
@Composable
internal fun ReceiptSection(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Receipt", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        ReceiptPaper(
            listOf("The amount", "The fields", "What can be added").map { part ->
                @Composable { Text(part, Modifier.fillMaxWidth(), color = scheme.onSurface, textAlign = TextAlign.Center) }
            },
        )
        ReceiptPaper(
            listOf("Coming out", "Not there yet").map { part ->
                @Composable { Text("$part\n\n\n", Modifier.fillMaxWidth(), color = scheme.onSurfaceVariant, textAlign = TextAlign.Center) }
            },
            shown = { 0.7f },
        )
    }
}
