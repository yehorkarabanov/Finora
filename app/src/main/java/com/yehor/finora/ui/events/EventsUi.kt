package com.yehor.finora.ui.events

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.Avatar
import com.yehor.finora.designsystem.component.display.AvatarPerson
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.EventBalance
import com.yehor.finora.domain.event.EventPerson
import com.yehor.finora.domain.event.EventPurchase
import com.yehor.finora.domain.event.EventState
import com.yehor.finora.domain.event.Owed
import com.yehor.finora.domain.event.PartyShare
import com.yehor.finora.domain.money.Money
import com.yehor.finora.ui.analytics.stepDateLabel
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.MoneyRow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// What the event screens, Home and the split page say in the same words.

@Composable
internal fun EventPerson.avatar(): AvatarPerson =
    AvatarPerson(name, MaterialTheme.finance.accent(ColorPalette.resolve(color, ColorPalette.ACCOUNT_DEFAULT)))

/** Me among the people of an event. */
@Composable
internal fun myAvatar(): AvatarPerson = AvatarPerson(stringResource(R.string.split_me), MaterialTheme.colorScheme.primary)

/** [person] with me standing for null, as [PartyShare] and [EventBalance] have it. */
@Composable
internal fun avatarOf(person: EventPerson?): AvatarPerson = person?.avatar() ?: myAvatar()

/** "Auchan: food, drinks", or the category of a purchase without a note. */
@Composable
internal fun EventPurchase.title(): String = note ?: category?.name ?: stringResource(R.string.event_purchase_untitled)

/** "I paid" or "Vadym paid". */
@Composable
internal fun EventPurchase.paidBy(): String =
    payer?.let { stringResource(R.string.event_paid_by, it.name) } ?: stringResource(R.string.event_paid_by_me)

/** "31 Dec": purchases of an event are about days, not minutes. */
@Composable
internal fun EventPurchase.day(): String = stepDateLabel(
    Instant.ofEpochMilli(occurredAt).atZone(ZoneId.systemDefault()).toLocalDate(),
    LocalDate.now(),
    LocalConfiguration.current.locales[0],
)

/** "2 not split", "split" or "no purchases yet". */
@Composable
internal fun Event.stateText(): String = when (state) {
    EventState.EMPTY -> stringResource(R.string.event_state_empty)
    EventState.SPLIT -> stringResource(R.string.event_state_split)
    EventState.NOT_SPLIT, EventState.PARTLY_SPLIT -> pluralStringResource(R.plurals.event_state_unsplit, unsplit.size, unsplit.size)
}

/** Currencies a row has room for; the event's page has them all. */
private const val SHOWN_CURRENCIES = 3

/** One event in a list: what was spent together and how much of it still waits to be split. */
@Composable
internal fun EventRow(event: Event, onOpen: (Long) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val people = event.people.size + 1
    MoneyRow(
        icon = { RoundIcon(AppIcons.Event, if (event.isOpen) scheme.primary else scheme.onSurfaceVariant) },
        title = event.name,
        subtitle = listOf(
            pluralStringResource(R.plurals.event_purchases, event.purchases.size, event.purchases.size),
            pluralStringResource(R.plurals.event_people_count, people, people),
        ).joinToString(" · "),
        // Currencies are never added together.
        amounts = event.totals.take(SHOWN_CURRENCIES).map { it.format() },
        note = event.stateText(),
        noteColor = if (event.isOpen && event.purchases.isNotEmpty()) scheme.primary else scheme.onSurfaceVariant,
        modifier = modifier,
        onClick = { onOpen(event.id) },
        titleWeight = FontWeight.SemiBold,
    )
}

/**
 * "Vadym → me 36.00 zł": who owes whom, with the debts between others in a card of their own, since they are never
 * written to accounts. [debtNow] is what a person's debt is at the moment, and a tap opens it.
 */
@Composable
internal fun OwedLists(
    owed: List<Owed>,
    modifier: Modifier = Modifier,
    debtNow: (EventPerson) -> Money? = { null },
    onOpenDebt: ((accountId: Long) -> Unit)? = null,
) {
    val (mine, others) = owed.partition { it.isMine }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
        if (mine.isNotEmpty()) OwedCard(mine, debtNow, onOpenDebt)
        if (others.isNotEmpty()) {
            Text(
                stringResource(R.string.event_owed_others),
                Modifier.padding(start = FinoraSpacing.xs, top = FinoraSpacing.xs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OwedCard(others)
        }
    }
}

@Composable
private fun OwedCard(owed: List<Owed>, debtNow: (EventPerson) -> Money? = { null }, onOpenDebt: ((accountId: Long) -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    GroupedCard(Modifier.fillMaxWidth()) {
        owed.forEachIndexed { i, line ->
            if (i > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            val person = line.from ?: requireNotNull(line.to)
            val account = person.account?.id?.takeIf { line.isMine }
            MoneyRow(
                icon = { Avatar(person.avatar()) },
                title = line.text(),
                subtitle = if (line.isMine) debtNow(person)?.let { debtText(it) } else null,
                amounts = listOf(line.amount.format()),
                amountColor = when {
                    !line.isMine -> scheme.onSurfaceVariant
                    line.from == null -> MaterialTheme.finance.negative
                    else -> scheme.onSurface
                },
                onClick = if (account != null && onOpenDebt != null) ({ onOpenDebt(account) }) else null,
            )
        }
    }
}

/** Where the debt stands today, in words: under "Vadym → me" a bare minus would say the opposite. */
@Composable
private fun debtText(balance: Money): String = when {
    balance.amountMinor > 0 -> stringResource(R.string.event_debt_now_theirs, balance.format())
    balance.amountMinor < 0 -> stringResource(R.string.event_debt_now_mine, (-balance).format())
    else -> stringResource(R.string.event_debt_now_none)
}

/** "Vadym → me". */
@Composable
internal fun Owed.text(): String = stringResource(
    R.string.event_owes,
    from?.name ?: stringResource(R.string.split_me),
    to?.name ?: stringResource(R.string.event_owes_me),
)
