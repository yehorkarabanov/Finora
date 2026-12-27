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
import com.yehor.finora.designsystem.dots.BalanceStrip
import com.yehor.finora.designsystem.dots.DotDisplay
import com.yehor.finora.designsystem.dots.stripDots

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
        ReceiptPaper(
            listOf<@Composable () -> Unit>(
                { DotDisplay("−", "54.45", "$", scheme.onSurface) },
                { DotDisplay("−", "1,234.50", "zł", scheme.onSurface) },
                { DotDisplay("+", "5 000", "CHF", scheme.onSurface) },
                { DotDisplay("−", "123,456,789,012.45", "$", scheme.onSurface) },
                { DotDisplay("−", "54.45", "$", scheme.error) },
                { DotDisplay("−", "54.45", "$", scheme.onSurface, light = { 400f }) },
                { DotDisplay("−", "1’234.50", "CHF", scheme.onSurface) },
                {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        stripDots(31_200, -5_445)?.let { BalanceStrip(it, incoming = false) }
                        stripDots(421_840, 5_445)?.let { BalanceStrip(it, incoming = true) }
                        stripDots(10_000, -10_001)?.let { BalanceStrip(it, incoming = false) }
                    }
                },
            ),
        )
    }
}
