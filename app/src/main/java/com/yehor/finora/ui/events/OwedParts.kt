package com.yehor.finora.ui.events

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.event.EventPerson
import com.yehor.finora.domain.event.EventTransfer
import com.yehor.finora.domain.event.Owed
import com.yehor.finora.domain.event.OwedPart
import com.yehor.finora.domain.event.OwedReason
import com.yehor.finora.domain.event.ShareOrigin
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.ui.common.MoneyRow
import com.yehor.finora.ui.split.day
import com.yehor.finora.ui.split.label
import com.yehor.finora.ui.split.shortRate

// What a line of "who owes whom" is made of, the same before the split and after it.

/**
 * The [parts] of a [line], each with how it was worked out: "138.10 $ ÷ 5". What came back [outside] of the event ends the
 * list.
 */
@Composable
internal fun OwedPartsCard(parts: List<OwedPart>, line: Owed, outside: Money? = null) {
    GroupedCard(Modifier.fillMaxWidth()) {
        parts.forEachIndexed { i, part ->
            if (i > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            PartRow(part, line)
        }
        if (outside != null) {
            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            MoneyRow(
                { RoundIcon(AppIcons.Transfer, MaterialTheme.colorScheme.onSurfaceVariant) },
                stringResource(R.string.event_line_outside),
                null,
                listOf(outside.format()),
                amountStyle = AmountSmallStyle,
            )
        }
    }
}

@Composable
private fun PartRow(part: OwedPart, line: Owed) {
    when (val source = part.source) {
        is OwedReason.Source.Purchase -> MoneyRow(
            { PurchaseIcon(source.purchase) },
            source.purchase.title(),
            "${source.purchase.paidBy()} · ${source.purchase.day()}",
            listOf(part.amount.format()),
            amountStyle = AmountSmallStyle,
            // A minus is what the other one of the two had, so it says whose share it is.
            details = part.origin?.text(part.amount.currency)?.let { if (part.amount.amountMinor < 0) "${shareOf(line.to)}: $it" else it },
        )
        is OwedReason.Source.Transfer -> MoneyRow(
            { RoundIcon(if (source.transfer.isMove) AppIcons.People else AppIcons.Transfer, MaterialTheme.colorScheme.primary) },
            source.transfer.title(line.person),
            eventDay(source.transfer.occurredAt),
            listOf(part.amount.format()),
            amountStyle = AmountSmallStyle,
        )
    }
}

@Composable
private fun shareOf(person: EventPerson?): String =
    if (person == null) stringResource(R.string.split_my_share) else stringResource(R.string.split_share_of, person.name)

/** What a transfer was, seen from [person]'s line. */
@Composable
internal fun EventTransfer.title(person: EventPerson?): String = when {
    from != null && to != null -> stringResource(R.string.event_line_moved, (if (from.id == person?.id) to else from).name)
    to == null -> stringResource(R.string.event_line_paid)
    else -> stringResource(R.string.event_line_paid_by_me)
}

/** "138.10 $ ÷ 5", and for a debt [recordedIn] another currency "= 27.62 $" and the rate it was put on the debt at. */
@Composable
private fun ShareOrigin.text(recordedIn: Currency): String {
    val whole = total.format()
    val isRest = equalOf != total
    val converted = recordedIn != share.currency
    val worked = when (val rule = rule) {
        ShareRule.Equal -> when {
            !isRest && equalParts == 1 -> stringResource(R.string.event_part_whole)
            !isRest -> stringResource(R.string.event_part_equal, whole, equalParts)
            equalParts == 1 -> stringResource(R.string.event_part_rest, whole)
            else -> stringResource(R.string.event_part_rest_equal, equalOf.format(), equalParts)
        }
        is ShareRule.Fraction -> stringResource(R.string.event_part_of, rule.label(), whole)
        is ShareRule.Percent -> stringResource(R.string.event_part_of, rule.label(), whole)
        is ShareRule.Exact -> stringResource(R.string.event_part_exact, share.format(), whole)
    }.let { if (converted && rule !is ShareRule.Exact) "$it = ${share.format()}" else it }
    if (!converted) return worked
    val debt = rate?.let { stringResource(R.string.event_part_debt_at_rate, recordedIn.code, it.shortRate(), it.day()) }
        ?: stringResource(R.string.event_part_debt, recordedIn.code)
    return "$worked\n$debt"
}

/** A line of small print between the parts and what they come to. */
@Composable
internal fun OwedNote(text: String) = Text(
    text,
    Modifier.padding(horizontal = FinoraSpacing.xs),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)
