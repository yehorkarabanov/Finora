package com.yehor.finora.ui.events

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.SecondaryButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.EventPerson
import com.yehor.finora.domain.event.EventTransfer
import com.yehor.finora.domain.event.Owed
import com.yehor.finora.domain.event.OwedReason
import com.yehor.finora.domain.event.owed
import com.yehor.finora.domain.event.reasonsFor
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Money
import com.yehor.finora.ui.common.MoneyRow
import com.yehor.finora.ui.split.BillFooter

/** What can be done about a line of "who owes whom". */
internal class OwedActions(
    /** Opens a transfer that takes the money in, or gives it back. */
    val onSettle: () -> Unit = {},
    val onOpenDebt: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/**
 * One [line] of an [event] explained: the purchases it comes from, what was moved and what has come back. [debt] is the
 * person's whole debt now.
 */
@Composable
internal fun OwedSheet(event: Event, line: Owed, debt: Money?, actions: OwedActions) {
    FinoraSheet(onDismiss = actions.onDismiss) {
        SheetHeader(line.text())
        OwedSheetContent(event, line, debt, actions)
    }
}

/** The sheet's content without its window and title, for tests, previews and the guide. */
@Composable
internal fun OwedSheetContent(
    event: Event,
    line: Owed,
    debt: Money?,
    actions: OwedActions,
    modifier: Modifier = Modifier,
    settleModifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val reasons = remember(event, line) { event.reasonsFor(line) }
    val left = line.open(debt)
    // Lines between others may be folded out of several debts, and then no purchase explains one of them.
    val explained = reasons.isNotEmpty() && reasons.map { it.first }.reduce(Money::plus) == line.amount
    val text = reminderText(event, line, left, if (explained) reasons else emptyList())
    val remind = stringResource(R.string.event_remind)
    Column(modifier) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
            if (explained) {
                GroupedCard(Modifier.fillMaxWidth()) {
                    reasons.forEachIndexed { i, (amount, source) ->
                        if (i > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                        ReasonRow(amount, source, line)
                    }
                    if (left != line.amount) {
                        FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                        MoneyRow(
                            { RoundIcon(AppIcons.Transfer, MaterialTheme.colorScheme.onSurfaceVariant) },
                            stringResource(R.string.event_line_outside),
                            null,
                            listOf((left - line.amount).format()),
                            amountStyle = AmountSmallStyle,
                        )
                    }
                }
            } else {
                SheetNote(stringResource(R.string.event_line_folded))
            }
            if (left != line.amount) SheetNote(stringResource(R.string.event_line_outside_note))
            BillFooter(stringResource(R.string.event_line_left), left)
        }
        Column(
            Modifier.fillMaxWidth().padding(bottom = FinoraSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val account = line.person?.account?.takeIf { line.isMine }
            if (account?.status == AccountStatus.ACTIVE && left.amountMinor > 0) {
                PrimaryButton(stringResource(if (line.to == null) R.string.event_paid_back else R.string.event_i_pay_back), actions.onSettle, settleModifier)
            }
            if (line.from != null && left.amountMinor > 0) {
                SecondaryButton(remind, { AiApps.shareText(context, text, remind) }, Modifier.fillMaxWidth(), icon = AppIcons.Share)
            }
            if (account != null) TextAction(stringResource(R.string.event_open_debt), actions.onOpenDebt)
        }
    }
}

@Composable
private fun SheetNote(text: String) = Text(
    text,
    Modifier.padding(horizontal = FinoraSpacing.xs),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun ReasonRow(amount: Money, source: OwedReason.Source, line: Owed) {
    when (source) {
        is OwedReason.Source.Purchase -> MoneyRow(
            { PurchaseIcon(source.purchase) },
            source.purchase.title(),
            "${source.purchase.paidBy()} · ${source.purchase.day()}",
            listOf(amount.format()),
            amountStyle = AmountSmallStyle,
        )
        is OwedReason.Source.Transfer -> MoneyRow(
            { RoundIcon(if (source.transfer.isMove) AppIcons.People else AppIcons.Transfer, MaterialTheme.colorScheme.primary) },
            source.transfer.title(line.person),
            eventDay(source.transfer.occurredAt),
            listOf(amount.format()),
            amountStyle = AmountSmallStyle,
        )
    }
}

/** What a transfer was, seen from [person]'s line. */
@Composable
private fun EventTransfer.title(person: EventPerson?): String = when {
    from != null && to != null -> stringResource(R.string.event_line_moved, (if (from.id == person?.id) to else from).name)
    to == null -> stringResource(R.string.event_line_paid)
    else -> stringResource(R.string.event_line_paid_by_me)
}

/** A message for the one who owes: the event, how much, and what for. */
@Composable
private fun reminderText(event: Event, line: Owed, left: Money, reasons: List<Pair<Money, OwedReason.Source>>): String {
    val parts = reasons.map { (amount, source) ->
        when (source) {
            is OwedReason.Source.Purchase -> source.purchase.title()
            is OwedReason.Source.Transfer -> source.transfer.title(line.person)
        } + ": ${amount.format()}"
    }
    val outside = (left - line.amount).takeIf { it.amountMinor != 0L && parts.isNotEmpty() }?.let { "${stringResource(R.string.event_line_outside)}: ${it.format()}" }
    val lines = parts + listOfNotNull(outside)
    val details = if (lines.size > 1) listOf("") + lines else emptyList()
    return (listOf(event.name, "${line.text()}: ${left.format()}") + details).joinToString("\n")
}

// ---- Previews ----

@Composable
private fun OwedSheetPreview(dark: Boolean) = PreviewTheme(dark) {
    val event = previewEvent(split = true)
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        OwedSheetContent(event, event.owed().first(), debt = null, OwedActions(), Modifier.padding(horizontal = FinoraSpacing.xl))
    }
}

@Preview(name = "Why Vadym owes me · light", widthDp = 380, heightDp = 560)
@Composable
private fun OwedSheetLightPreview() = OwedSheetPreview(false)

@Preview(name = "Why Vadym owes me · dark", widthDp = 380, heightDp = 560)
@Composable
private fun OwedSheetDarkPreview() = OwedSheetPreview(true)
