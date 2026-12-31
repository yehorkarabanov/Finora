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
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.input.FieldHead
import com.yehor.finora.designsystem.component.input.FormTextRow
import com.yehor.finora.designsystem.component.input.SegmentedToggles
import com.yehor.finora.designsystem.component.input.Shortcut
import com.yehor.finora.designsystem.component.input.ShortcutRow
import com.yehor.finora.designsystem.component.list.ConditionRow
import com.yehor.finora.designsystem.component.list.ConditionRowInset
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.RowOutcome
import com.yehor.finora.designsystem.component.list.ShelfAside
import com.yehor.finora.designsystem.component.list.ShelfIcon
import com.yehor.finora.designsystem.component.list.ShelfRow
import com.yehor.finora.designsystem.component.list.ShelfSign
import com.yehor.finora.designsystem.component.list.ShelfValue
import com.yehor.finora.designsystem.component.receipt.DetailsAmount
import com.yehor.finora.designsystem.component.receipt.DetailsField
import com.yehor.finora.designsystem.component.receipt.DetailsForm
import com.yehor.finora.designsystem.component.receipt.DetailsGroup
import com.yehor.finora.designsystem.component.receipt.DetailsKind
import com.yehor.finora.designsystem.component.receipt.FieldButton
import com.yehor.finora.designsystem.component.receipt.FileLine
import com.yehor.finora.designsystem.component.receipt.FilePaper
import com.yehor.finora.designsystem.component.receipt.GroupPart
import com.yehor.finora.designsystem.component.receipt.RoutePair
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.nothing.dots.BalanceStrip
import com.yehor.finora.designsystem.nothing.dots.DotDisplay
import com.yehor.finora.designsystem.nothing.dots.stripDots
import com.yehor.finora.designsystem.nothing.receipt.ReceiptPaper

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
        FilePaper(
            "Finora-transactions-2026-12-31.csv", 412, "transactions",
            listOf(FileLine("Jan 3", "Groceries", "−318.40 ₴"), FileLine("Jan 4", "Salary", "+42 000.00 ₴"), FileLine("Jan 5", "Transfers", "−1 250.00 $")),
            empty = "", spoken = "", openLabel = "", onOpen = {},
        )
        SegmentedToggles(listOf("Expenses", "Income", "Transfers"), listOf(true, true, false), {})
        GroupedCard(Modifier.fillMaxWidth()) {
            ConditionRow(AppIcons.Calendar, "Period", "All time", chosen = false, onClick = {})
            FinoraDivider(start = ConditionRowInset, end = ListRowInset)
            ConditionRow(AppIcons.Tag, "Tags", "work, a trip to the sea with everybody", chosen = true, onClick = {}, note = "all at once")
        }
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

@Composable
internal fun DetailsFormSection(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val rows: @Composable () -> Unit = { FormRows() }
        GroupedCard(Modifier.fillMaxWidth()) { rows() }
        ReceiptPaper(listOf(rows))
        val amount = DetailsAmount("−", "90.00", "$", isError = false, editLabel = "Edit amount", onEdit = {})
        DetailsForm(amount, sampleFields())
    }
}

/** A field of every kind that looks like nothing else: From and To, a divided bill, and what is not filled in yet. */
@Composable
private fun sampleFields() = listOf(
    DetailsField(DetailsKind.ROUTE) {
        RoutePair(
            from = { ShelfRow({ ShelfIcon(AppIcons.Currency) }, "From", onClick = {}, trailing = { ShelfValue("Cash") }) },
            swap = { RoundIconButton(AppIcons.SwapVertical, "Swap accounts", {}) },
            to = { swap -> ShelfRow({ ShelfIcon(AppIcons.Currency) }, "To", onClick = {}, trailing = { ShelfValue("Card"); swap?.invoke() }) },
        )
    },
    DetailsField(DetailsKind.SPLIT) {
        DetailsGroup(
            "Split",
            listOf(GroupPart("Denys", "30.00 $"), GroupPart("Anna", "30.00 $"), GroupPart("My share", "30.00 $")),
            onOpen = {},
            notes = {},
            row = { ShelfRow({ ShelfIcon(AppIcons.People) }, "Split", onClick = {}, trailing = { ShelfValue("my share 30.00 $") }) },
        )
    },
    DetailsField(DetailsKind.EXTRA, FieldButton("Tags", AppIcons.Tag) {}) {
        ShelfRow({ ShelfIcon(AppIcons.Tag) }, "Tags", onClick = {}, trailing = { ShelfSign(AppIcons.Add) })
    },
    DetailsField(DetailsKind.EXTRA, FieldButton("Event", AppIcons.Event) {}) {
        ShelfRow({ ShelfIcon(AppIcons.Event) }, "Event", onClick = {}, trailing = { ShelfSign(AppIcons.Add) })
    },
)

/** The same rows in a card and on a receipt. */
@Composable
private fun FormRows() {
    val scheme = MaterialTheme.colorScheme
    Column {
        FormTextRow({ ShelfIcon(AppIcons.Edit) }, "Shop or description", "Novus, food for the week", {}, "", singleLine = false, maxLines = 3, head = FieldHead("Today, 9:41") { ShelfIcon(AppIcons.Tag) })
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
        ShelfRow({ ShelfIcon(AppIcons.Tag) }, "Category", onClick = {}, trailing = { ShelfSign() })
    }
}
