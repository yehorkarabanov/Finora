package com.yehor.finora.designsystem.component.receipt

import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.component.display.PrintedWordmark
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.controlSurface
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.nothing.dots.DotDisplay
import com.yehor.finora.designsystem.nothing.receipt.LocalOnReceipt
import com.yehor.finora.designsystem.nothing.receipt.ReceiptPaper
import com.yehor.finora.designsystem.theme.DetailsLook
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.PillShape

/**
 * What a field of the details is about, which decides where a receipt has it. [ROUTE] is From and To of a transfer,
 * [SHORTCUTS] what can be chosen with one tap, [PAYMENT] several accounts that pay, [EXTRA] whatever is optional.
 */
enum class DetailsKind { NOTE, ROUTE, CATEGORY, SHORTCUTS, ACCOUNT, DATE, PAYMENT, SPLIT, EXTRA }

/** One field of a form. With [button] a receipt shows a button in place of an empty field. */
class DetailsField(val kind: DetailsKind, val button: FieldButton? = null, val content: @Composable () -> Unit)

class FieldButton(val label: String, val icon: ImageVector, val onClick: () -> Unit)

/** The amount at the top of a receipt; a press on it calls [onEdit], which [editLabel] says to a screen reader. */
@Immutable
class DetailsAmount(val sign: String, val number: String, val symbol: String, val isError: Boolean, val editLabel: String, val onEdit: () -> Unit)

/** What a receipt has under the amount, part by part. Kinds of one part keep the order they have in the part. */
private val ReceiptOrder = listOf(
    listOf(DetailsKind.NOTE),
    listOf(DetailsKind.ROUTE),
    listOf(DetailsKind.CATEGORY, DetailsKind.SHORTCUTS, DetailsKind.ACCOUNT, DetailsKind.DATE),
    listOf(DetailsKind.PAYMENT),
    listOf(DetailsKind.SPLIT),
    listOf(DetailsKind.EXTRA),
)

/** The parts of a receipt, from the top. */
internal fun receiptParts(kinds: List<DetailsKind>): List<List<DetailsKind>> =
    ReceiptOrder.map { part -> part.flatMap { kind -> kinds.filter { it == kind } } }.filter { it.isNotEmpty() }

/**
 * The details of an operation: [fields] in their order on one card with the shortcuts under it, or a receipt that begins
 * with [amount] and has them in an order of its own ([receiptParts]). [lead] stands above both.
 */
@Composable
fun ColumnScope.DetailsForm(amount: DetailsAmount, fields: List<DetailsField>, lead: @Composable ColumnScope.() -> Unit = {}) {
    lead()
    when (LocalFinoraStyle.current.details) {
        DetailsLook.Sheet -> {
            val (shortcuts, rows) = fields.partition { it.kind == DetailsKind.SHORTCUTS }
            GroupedCard(Modifier.fillMaxWidth()) {
                rows.forEachIndexed { index, field ->
                    if (index > 0) DetailsDivider()
                    field.content()
                }
            }
            shortcuts.forEach { Box(Modifier.gapAbove(FinoraSpacing.lg)) { it.content() } }
        }

        DetailsLook.Receipt -> {
            val parts = receiptParts(fields.map { it.kind }).map { kinds -> kinds.distinct().flatMap { kind -> fields.filter { it.kind == kind } } }
            // The note is print of the same part as the amount.
            val (head, rest) = parts.partition { part -> part.first().kind == DetailsKind.NOTE }
            ReceiptPaper(
                listOf<@Composable () -> Unit>({ ReceiptHead(amount, head.flatten()) }) + rest.map { part -> @Composable { ReceiptPart(part) } },
                shown = LocalReceiptClock.current::grown,
            )
        }
    }
}

/** [gap] over what is there; nothing over a field that turned out to have nothing to show. */
private fun Modifier.gapAbove(gap: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val above = if (placeable.height == 0) 0 else gap.roundToPx()
    layout(placeable.width, placeable.height + above) { placeable.place(0, above) }
}

/** The line between two rows of one field, like From and To. There is none on a receipt. */
@Composable
fun DetailsDivider() {
    if (!LocalOnReceipt.current) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
}

@Composable
private fun ReceiptHead(amount: DetailsAmount, notes: List<DetailsField>) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
        PrintedWordmark(Modifier.clearAndSetSemantics {})
        val interaction = remember { MutableInteractionSource() }
        Box(
            Modifier
                .pressScale(interaction)
                .clip(FinoraShape.md)
                .clickable(interactionSource = interaction, indication = ripple(), onClickLabel = amount.editLabel, role = Role.Button, onClick = amount.onEdit)
                .heightIn(min = FinoraSize.touch),
            contentAlignment = Alignment.Center,
        ) {
            DotDisplay(
                amount.sign,
                amount.number,
                amount.symbol,
                color = if (amount.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                light = LocalReceiptClock.current::light,
            )
        }
        notes.forEach { it.content() }
    }
}

/** Rows, and under them the buttons of what is not filled in yet. */
@Composable
private fun ReceiptPart(fields: List<DetailsField>) {
    val (buttons, rows) = fields.partition { it.button != null }
    Column {
        rows.forEach { it.content() }
        if (buttons.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
                maxItemsInEachRow = if (isLargeText()) 1 else Int.MAX_VALUE,
            ) {
                buttons.forEach { field -> field.button?.let { FieldPill(it, Modifier.weight(1f)) } }
            }
        }
    }
}

@Composable
private fun FieldPill(button: FieldButton, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .heightIn(min = FinoraSize.touch)
            .pressScale(interaction)
            .clip(PillShape)
            .controlSurface()
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = button.onClick)
            .indication(interaction, ripple())
            .padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(button.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(IconSize.Small))
        Text(button.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}
