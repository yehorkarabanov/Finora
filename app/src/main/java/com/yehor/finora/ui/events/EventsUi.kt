package com.yehor.finora.ui.events

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.yehor.finora.R
import com.yehor.finora.designsystem.chart.ProgressLine
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.Avatar
import com.yehor.finora.designsystem.component.display.AvatarPerson
import com.yehor.finora.designsystem.component.display.AvatarStack
import com.yehor.finora.designsystem.component.display.FaceGrid
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.display.NoteTone
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.display.OwesText
import com.yehor.finora.designsystem.component.display.PersonFace
import com.yehor.finora.designsystem.component.display.ProgressIcon
import com.yehor.finora.designsystem.component.display.color
import com.yehor.finora.designsystem.component.display.figureAir
import com.yehor.finora.designsystem.component.display.labelDot
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.component.list.ExpandRow
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.cardSurface
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.OverlineStyle
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.mark
import com.yehor.finora.designsystem.theme.widgets
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.DEBT_ICON
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.EventBalance
import com.yehor.finora.domain.event.EventPerson
import com.yehor.finora.domain.event.EventPurchase
import com.yehor.finora.domain.event.EventState
import com.yehor.finora.domain.event.Owed
import com.yehor.finora.domain.event.OwedPart
import com.yehor.finora.domain.event.OwedReason
import com.yehor.finora.domain.event.PartyShare
import com.yehor.finora.domain.event.beforeConversion
import com.yehor.finora.domain.event.isSettled
import com.yehor.finora.domain.event.openLines
import com.yehor.finora.domain.event.partsOf
import com.yehor.finora.domain.event.sumByCurrency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.ui.analytics.stepDateLabel
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.MoneyRow
import com.yehor.finora.ui.common.shortWithSymbol
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// What the event screens, Home and the split page say in the same words.

@Composable
internal fun EventPerson.avatar(): AvatarPerson =
    AvatarPerson(name, MaterialTheme.finance.accent(ColorPalette.resolve(color, ColorPalette.ACCOUNT_DEFAULT)))

/** Somebody of a picker, who may have no place in the event yet. */
@Composable
internal fun avatarOf(account: Account): AvatarPerson =
    AvatarPerson(account.name, MaterialTheme.finance.accent(ColorPalette.resolve(account.color, ColorPalette.ACCOUNT_DEFAULT)))

/** Me among the people of an event. */
@Composable
internal fun myAvatar(): AvatarPerson = AvatarPerson(stringResource(R.string.split_me), MaterialTheme.colorScheme.primary, IconCatalog.get(DEBT_ICON))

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

@Composable
internal fun EventPurchase.day(): String = eventDay(occurredAt)

/** "31 Dec": what happens in an event is about days, not minutes. */
@Composable
internal fun eventDay(occurredAt: Long): String = stepDateLabel(
    Instant.ofEpochMilli(occurredAt).atZone(ZoneId.systemDefault()).toLocalDate(),
    LocalDate.now(),
    LocalConfiguration.current.locales[0],
)

/** "you get 216.00 zł" and "you owe 24.00 zł": what is still open between me and the others; null when nothing is. */
@Composable
internal fun Event.moneyText(debtOf: (accountId: Long) -> Money?): String? {
    val (toMe, byMe) = openLines(debtOf).partition { it.to == null }
    fun List<Owed>.sums() = map { it.amount }.sumByCurrency().joinToString(" + ") { it.format() }
    return listOfNotNull(
        toMe.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.event_state_to_get, it.sums()) },
        byMe.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.event_state_to_pay, it.sums()) },
    ).joinToString(" · ").ifEmpty { null }
}

/** "2 not split", then what is still to be paid, then "settled"; or "no purchases yet". */
@Composable
internal fun Event.stateText(debtOf: (accountId: Long) -> Money?): String = when (state) {
    EventState.EMPTY -> stringResource(R.string.event_state_empty)
    EventState.SPLIT -> moneyText(debtOf) ?: stringResource(R.string.event_state_settled)
    EventState.NOT_SPLIT, EventState.PARTLY_SPLIT -> pluralStringResource(R.plurals.event_state_unsplit, unsplit.size, unsplit.size)
}

/** Owing is only for a note that says nothing else: "you get" beside it is no debt. */
private fun Event.noteTone(debtOf: (accountId: Long) -> Money?): NoteTone = when {
    purchases.isEmpty() || isSettled(debtOf) -> NoteTone.Quiet
    !isOpen && openLines(debtOf).all { it.from == null } -> NoteTone.Owing
    else -> NoteTone.Waits
}

/** Whether the events have cards of their own instead of rows, and rows without lines between them. */
internal val eventsInWidgets: Boolean
    @Composable @ReadOnlyComposable get() = MaterialTheme.widgets

/** Between two rows of a card, in a look that has lines there. */
@Composable
internal fun EventDivider() {
    if (!eventsInWidgets) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
}

/** Currencies a row has room for; the event's page has them all. */
private const val SHOWN_CURRENCIES = 3

/** One event in a list: what was spent together, and what it still waits for. [debtOf] is the balance of an account now. */
@Composable
internal fun EventRow(
    event: Event,
    onOpen: (Long) -> Unit,
    modifier: Modifier = Modifier,
    /** In place of its state, where a title says that already. */
    note: String? = null,
    debtOf: (accountId: Long) -> Money? = { null },
) {
    val scheme = MaterialTheme.colorScheme
    val waits = !event.isSettled(debtOf)
    MoneyRow(
        icon = {
            val all = event.purchases.size
            ProgressIcon(all - event.unsplit.size, all, AppIcons.Event, if (waits) scheme.primary else scheme.onSurfaceVariant)
        },
        title = event.name,
        subtitle = event.countText(),
        // Currencies are never added together.
        amounts = event.totals.take(SHOWN_CURRENCIES).map { it.format() },
        note = note ?: event.stateText(debtOf),
        noteColor = event.noteTone(debtOf).color,
        noteMark = event.unsplit.isNotEmpty(),
        modifier = modifier,
        onClick = { onOpen(event.id) },
        titleWeight = FontWeight.SemiBold,
    )
}

/** "2 purchases · 5 people". */
@Composable
private fun Event.countText(): String = listOf(
    pluralStringResource(R.plurals.event_purchases, purchases.size, purchases.size),
    pluralStringResource(R.plurals.event_people_count, people.size + 1, people.size + 1),
).joinToString(" · ")

/** The month of the last purchase, "October" or "October 2025". */
@Composable
internal fun Event.monthText(): String? {
    val locale = LocalConfiguration.current.locales[0]
    val last = purchases.maxOfOrNull { it.occurredAt } ?: return null
    val day = Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault()).toLocalDate()
    return DateTimeFormatter.ofPattern(if (day.year == LocalDate.now().year) "LLLL" else "LLLL yyyy", locale).format(day)
}

/**
 * An event that waits for something, as a card of its own: its name and people, what was spent together, how far it is divided, and
 * what it waits for, with a dot: red for the user, green for money that comes to them.
 */
@Composable
internal fun EventCard(event: Event, onOpen: (Long) -> Unit, modifier: Modifier = Modifier, debtOf: (accountId: Long) -> Money? = { null }) {
    val scheme = MaterialTheme.colorScheme
    val touch = remember { MutableInteractionSource() }
    val small = MaterialTheme.typography.bodySmall
    Column(
        modifier.fillMaxWidth().pressScale(touch, PressScale.ROW).cardSurface()
            .clickable(touch, ripple(), role = Role.Button) { onOpen(event.id) }
            .padding(FinoraSpacing.lg),
        Arrangement.spacedBy(FinoraSpacing.md),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(FinoraSpacing.md), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(event.name, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(event.countText(), style = small, color = scheme.onSurfaceVariant)
            }
            // The words count them; beside a large text the circles would leave the name no room.
            if (event.people.isNotEmpty() && !isLargeText()) AvatarStack(event.people.map { it.avatar() }, max = 4, description = "")
        }
        val totals = event.totals
        if (totals.isNotEmpty()) {
            Column {
                MainFigure(totals.first().format(), FigureSize.Card, MaterialTheme.typography.headlineSmall, scheme.onSurface, Modifier.figureAir().shrinkToFit())
                totals.drop(1).take(SHOWN_CURRENCIES - 1).forEach { AmountText(it.format(), AmountStyle, scheme.onSurface, Modifier.shrinkToFit(), animate = false) }
            }
            ProgressLine(event.purchases.size - event.unsplit.size, event.purchases.size)
        }
        val dot = when {
            event.unsplit.isNotEmpty() -> MaterialTheme.mark
            totals.isEmpty() -> null
            event.openLines(debtOf).any { it.from == null } -> MaterialTheme.finance.negative
            else -> MaterialTheme.finance.income
        }
        val locale = LocalConfiguration.current.locales[0]
        Text(
            event.stateText(debtOf).replaceFirstChar { it.titlecase(locale) },
            if (dot != null) Modifier.labelDot(dot, small) else Modifier,
            style = small,
            color = scheme.onSurfaceVariant,
        )
    }
}

/**
 * "Vadym → me 36.00 zł": who owes whom, with the debts between others in a card of their own, since they are never
 * written to accounts. [debtNow] is what a person's debt is at the moment; without it a line says which purchases it comes
 * from, when [reasons] are given. [onOpen] explains a line.
 */
@Composable
internal fun OwedLists(
    owed: List<Owed>,
    modifier: Modifier = Modifier,
    debtNow: (EventPerson) -> Money? = { null },
    reasons: List<OwedReason> = emptyList(),
    onOpen: ((Owed) -> Unit)? = null,
    rowModifier: (Owed) -> Modifier = { Modifier },
) {
    val (mine, others) = owed.partition { it.isMine }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
        if (mine.isNotEmpty()) OwedCard(mine, debtNow, reasons, onOpen, rowModifier)
        if (others.isNotEmpty()) {
            Text(
                stringResource(R.string.event_owed_others),
                Modifier.padding(start = FinoraSpacing.xs, top = FinoraSpacing.xs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OwedCard(others, reasons = reasons, onOpen = onOpen, rowModifier = rowModifier)
        }
    }
}

/**
 * What the lines [owed] come to for me, before a split: how much I get and from whom, or what I owe, each on a card of its own, and
 * the debts between others under a row that opens them. [onOpen] explains the line of a face.
 */
@Composable
internal fun OwedResult(owed: List<Owed>, reasons: List<OwedReason>, onOpen: (Owed) -> Unit, modifier: Modifier = Modifier) {
    val (mine, others) = owed.partition { it.isMine }
    if (mine.isEmpty()) return OwedLists(owed, modifier, reasons = reasons, onOpen = onOpen)
    val (toGet, toPay) = mine.partition { it.to == null }
    var opened by rememberSaveable { mutableStateOf(false) }
    val reduceMotion = rememberReduceMotion()
    val cards = listOf(toGet, toPay).filter { it.isNotEmpty() }
    Column(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(WidgetGap)) {
            cards.forEach { lines ->
                GroupedCard(Modifier.fillMaxWidth()) {
                    val between = others.isNotEmpty() && lines === cards.last()
                    OwedSum(lines, onOpen, if (between) Modifier.padding(start = ListRowInset, end = ListRowInset, top = ListRowInset) else Modifier.padding(ListRowInset))
                    if (between) {
                        ExpandRow(null, stringResource(R.string.event_between_others, others.map { it.amount }.sums()), subtitle = null, opened, { opened = !opened })
                    }
                }
            }
        }
        AnimatedVisibility(opened && others.isNotEmpty(), enter = FinoraMotion.expandIn(reduceMotion), exit = FinoraMotion.collapseOut(reduceMotion)) {
            OwedLists(others, Modifier.padding(top = WidgetGap), reasons = reasons, onOpen = onOpen)
        }
    }
}

/** "72.00 zł · 5.00 €". */
private fun List<Money>.sums(): String = groupBy { it.currency }.values.joinToString(" · ") { same -> same.reduce(Money::plus).format() }

/** "You get back", the sum, and a face for each of [lines], which all go one way. */
@Composable
private fun OwedSum(lines: List<Owed>, onOpen: (Owed) -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val toGet = lines.first().to == null
    val totals = lines.groupBy { it.amount.currency }.values.map { same -> same.map { it.amount }.reduce(Money::plus) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
        Column(Modifier.semantics(mergeDescendants = true) { }) {
            Overline(
                stringResource(if (toGet) R.string.event_result_to_get else R.string.event_result_to_pay),
                Modifier.labelDot(if (toGet) MaterialTheme.finance.income else MaterialTheme.finance.negative, OverlineStyle),
            )
            MainFigure(totals.first().format(), FigureSize.Card, MaterialTheme.typography.headlineSmall, scheme.onSurface, Modifier.figureAir().shrinkToFit())
            totals.drop(1).forEach { AmountText(it.format(), AmountStyle, scheme.onSurface, Modifier.shrinkToFit(), animate = false) }
        }
        FaceGrid {
            lines.forEach { line ->
                PersonFace(requireNotNull(line.person).avatar(), { onOpen(line) }, value = shortWithSymbol(line.amount), onClickLabel = stringResource(R.string.event_line_open))
            }
        }
    }
}

@Composable
private fun OwedCard(
    owed: List<Owed>,
    debtNow: (EventPerson) -> Money? = { null },
    reasons: List<OwedReason> = emptyList(),
    onOpen: ((Owed) -> Unit)? = null,
    rowModifier: (Owed) -> Modifier = { Modifier },
) {
    val scheme = MaterialTheme.colorScheme
    GroupedCard(Modifier.fillMaxWidth()) {
        owed.forEachIndexed { i, line ->
            if (i > 0) EventDivider()
            val person = line.from ?: requireNotNull(line.to)
            val debt = if (line.isMine) debtNow(person) else null
            val left = line.open(debt)
            val parts = remember(reasons, line) { reasons.partsOf(line) }
            MoneyRow(
                icon = { Avatar(person.avatar()) },
                title = line.text(),
                titleContent = { line.OwesTitle(maxLines = 2) },
                modifier = rowModifier(line),
                subtitle = debt?.let { debtText(it) } ?: parts.takeIf { it.isNotEmpty() }?.sourceText(),
                amounts = listOf(line.amount.format()),
                // The rest came back, or was set off against another debt of theirs.
                note = when (left) {
                    // "25.41 €" for a purchase in dollars needs a word about where the euros come from.
                    line.amount -> parts.beforeConversion()?.let { stringResource(R.string.event_line_converted, it.format()) }
                    else -> if (left.amountMinor == 0L) stringResource(R.string.event_state_settled) else stringResource(R.string.event_line_rest, left.format())
                },
                amountColor = when {
                    !line.isMine || left.amountMinor == 0L -> scheme.onSurfaceVariant
                    line.from == null -> MaterialTheme.finance.negative
                    else -> scheme.onSurface
                },
                onClick = onOpen?.let { { it(line) } },
                onClickLabel = stringResource(R.string.event_line_open),
            )
        }
    }
}

/** The one purchase a line comes from, or how many there are. */
@Composable
private fun List<OwedPart>.sourceText(): String? {
    val purchases = map { it.source }.filterIsInstance<OwedReason.Source.Purchase>()
    return purchases.singleOrNull()?.purchase?.title() ?: purchases.size.takeIf { it > 1 }?.let { pluralStringResource(R.plurals.event_purchases, it, it) }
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
internal fun Owed.text(): String = stringResource(R.string.event_owes, fromName(), toName())

@Composable
private fun Owed.fromName(): String = from?.name ?: stringResource(R.string.split_me)

@Composable
private fun Owed.toName(): String = to?.name ?: stringResource(R.string.event_owes_me)

/** [text] as the title of a row or a sheet. */
@Composable
internal fun Owed.OwesTitle(maxLines: Int = Int.MAX_VALUE) = OwesText(fromName(), toName(), text(), maxLines = maxLines)
