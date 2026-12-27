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
import com.yehor.finora.designsystem.component.input.FormTextRow
import com.yehor.finora.designsystem.component.input.Shortcut
import com.yehor.finora.designsystem.component.input.ShortcutRow
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.RowOutcome
import com.yehor.finora.designsystem.component.list.ShelfArrow
import com.yehor.finora.designsystem.component.list.ShelfAside
import com.yehor.finora.designsystem.component.list.ShelfIcon
import com.yehor.finora.designsystem.component.list.ShelfRow
import com.yehor.finora.designsystem.component.list.ShelfValue
import com.yehor.finora.designsystem.component.receipt.ReceiptPaper
import com.yehor.finora.designsystem.dots.BalanceStrip
import com.yehor.finora.designsystem.dots.DotDisplay
import com.yehor.finora.designsystem.dots.stripDots
import com.yehor.finora.designsystem.icon.AppIcons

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
        val rows: @Composable () -> Unit = { FormRows() }
        GroupedCard(Modifier.fillMaxWidth()) { rows() }
        ReceiptPaper(listOf(rows))
    }
}

/** The same rows in a card and on a receipt. */
@Composable
private fun FormRows() {
    val scheme = MaterialTheme.colorScheme
    Column {
        FormTextRow({ ShelfIcon(AppIcons.Edit) }, "Shop or description", "Novus, food for the week", {}, "", singleLine = false, maxLines = 3)
        ShelfRow({ ShelfIcon(AppIcons.Tag) }, "Category", onClick = {}, tint = scheme.error, supporting = "in Food", trailing = { ShelfValue("Groceries") })
        ShortcutRow(
            "Recent",
            listOf("Groceries", "Café", "Transport", "Health", "Home").map { Shortcut(it, AppIcons.Tag, scheme.error, it == "Groceries") {} },
        )
        ShelfRow(
            { ShelfIcon(AppIcons.Currency) },
            "Account",
            onClick = {},
            outcome = RowOutcome("312.00 $ → 257.55 $ after saving", "Left", "257.55 $", belowZero = false, before = 31_200, change = -5_445, strip = true),
            trailing = { ShelfValue("Cash"); ShelfAside("312.00 $") },
        )
        ShelfRow(
            { ShelfIcon(AppIcons.Currency) },
            "From",
            onClick = {},
            supporting = "Choose different accounts",
            supportingIsError = true,
            outcome = RowOutcome("20.00 $ → -34.45 $ after saving", "Left", "-34.45 $", belowZero = true, before = 2_000, change = -5_445, strip = true),
            trailing = { ShelfValue("The account of the whole family for the house") },
        )
        ShelfRow({ ShelfIcon(AppIcons.People) }, "Split", onClick = null, supporting = "Enter the amount first")
        ShelfRow({ ShelfIcon(AppIcons.Tag) }, "Category", onClick = {}, trailing = { ShelfArrow() })
    }
}
