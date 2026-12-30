package com.yehor.finora.ui.common

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.FinoraBadge
import com.yehor.finora.designsystem.component.display.InlineMark
import com.yehor.finora.designsystem.component.display.TintedBadge
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.AmountSigns
import com.yehor.finora.domain.money.shownAmount
import com.yehor.finora.domain.operation.SplitView
import com.yehor.finora.domain.operation.TransactionEntryView
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.operation.shownFor
import com.yehor.finora.domain.operation.splitView
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** A transfer has two entries; the source is the negative one, whatever order they are stored in. */
private fun transferSides(item: TransactionItem): Pair<TransactionEntryView, TransactionEntryView>? {
    if (item.type != OperationType.TRANSFER || item.entries.size != 2) return null
    val (a, b) = item.entries
    return if (a.money.amountMinor <= b.money.amountMinor) a to b else b to a
}

@Composable
private fun rowTitle(item: TransactionItem, sides: Pair<TransactionEntryView, TransactionEntryView>?): String = when {
    sides != null -> "${sides.first.account.name} → ${sides.second.account.name}"
    else -> item.description?.takeIf { it.isNotBlank() } ?: item.category?.name
        ?: stringResource(if (item.type == OperationType.TRANSFER) R.string.transaction_kind_transfer else R.string.picker_uncategorized)
}

/** What a row of [item] says, in one line: [title], which may be cut where room is short, and [rest], which may not. */
data class TransactionLine(val title: String, val rest: String)

/** The amount and the paying accounts of [item]; the title of a transfer already names its accounts. */
@Composable
fun transactionLine(item: TransactionItem): TransactionLine {
    val sides = transferSides(item)
    val paid = sides?.second?.money ?: if (item.payment != null) -item.total else item.payer.money
    val amount = if (sides != null) paid.format() else shownAmount(paid.amountMinor, paid.currency, AmountSigns.Both)
    val accounts = item.payment?.parts?.joinToString { it.account.name } ?: item.payer.account.name
    return TransactionLine(rowTitle(item, sides), listOfNotNull(amount, accounts.takeIf { sides == null }).joinToString(" · "))
}

/**
 * One transaction: category-colored round icon, title, "Category · Account" with tag chips, amount and time.
 * Transfers read "A → B" with the sent / received pair. Place it inside a `GroupedCard`; it has no background.
 *
 * A shared expense shows the full amount, with who shared it: every share as a line when [showShares], else in one line
 * instead of the category and account. When only debts of it are among the chosen [accountIds], the row shows their shares.
 * A purchase of an event that is not split yet has a mark with the event's name.
 *
 * A payment from several accounts is one row with a link mark: what each account paid comes first among the lines, or their
 * names stand in place of the account. Of the chosen [accountIds] only theirs is shown; a single one is an ordinary row.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransactionRow(
    item: TransactionItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accountIds: Set<Long> = emptySet(),
    showShares: Boolean = false,
    /** One line under the title: tags among its words instead of badges, and a transfer says only its sums. Large text has no room for that. */
    brief: Boolean = false,
) {
    val split = splitView(item, accountIds)
    val shown = item.shownFor(accountIds)
    // The accounts that have a line of their own.
    val payers = when (split) {
        // With only debts chosen it is about their shares, not about who paid.
        is SplitView.Shares -> emptyList()
        is SplitView.Apart -> split.payers
        is SplitView.Whole, null -> shown.payment?.parts.orEmpty().takeIf { it.size > 1 }.orEmpty()
    }
    val isTransfer = item.type == OperationType.TRANSFER
    val uncategorized = stringResource(R.string.picker_uncategorized)
    val transferLabel = stringResource(R.string.transaction_kind_transfer)
    val timeFormat = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    val time = remember(item.occurredAt) {
        Instant.ofEpochMilli(item.occurredAt).atZone(ZoneId.systemDefault()).format(timeFormat)
    }

    val transferSides = transferSides(item)
    val pairDiffers = transferSides != null && !(
        transferSides.first.money.currency.code == transferSides.second.money.currency.code &&
            -transferSides.first.money.amountMinor == transferSides.second.money.amountMinor
        )

    val inLine = brief && !isLargeText()
    val tagWords = if (inLine) item.tags.take(2).map { "#${it.name}" } + listOfNotNull("+${item.tags.size - 2}".takeIf { item.tags.size > 2 }) else emptyList()
    val description = item.description?.takeIf { it.isNotBlank() }
    val title = rowTitle(item, transferSides)
    val accountName = when {
        // They are the row's lines.
        payers.isNotEmpty() && showShares -> null
        payers.isNotEmpty() -> payers.joinToString { it.account.name }
        shown.entries.isEmpty() -> null
        else -> shown.payer.account.name
    }
    val subtitle = when {
        transferSides != null -> listOfNotNull(
            description ?: transferLabel.takeUnless { inLine && pairDiffers },
            if (pairDiffers) "${transferSides.first.money.format().removePrefix("-")} → ${transferSides.second.money.format()}" else null,
        ).joinToString(" · ")
        split is SplitView.Shares -> stringResource(R.string.split_of_total, shortWithSymbol(split.paid), split.payers.joinToString { it.name })
        split is SplitView.Whole && !showShares -> stringResource(
            R.string.split_line,
            shortNumber(split.mine),
            split.shares.joinToString { it.account.name },
        )
        // When there is no description the title already is the category, so don't repeat it.
        description != null -> (listOf(item.category?.name ?: uncategorized) + tagWords + listOfNotNull(accountName)).joinToString(" · ")
        else -> (tagWords + listOfNotNull(accountName)).joinToString(" · ")
    }

    // What is mine must not be cut to "My…" beside a large amount.
    val subtitleBelow = isLargeText() && (split is SplitView.Shares || ((split != null || payers.isNotEmpty()) && !showShares))

    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interaction, PressScale.ROW)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.md),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
        ) {
            val category = item.category
            when {
                isTransfer -> NeutralBadge(AppIcons.Transfer)
                category == null -> NeutralBadge(AppIcons.Help)
                else -> RoundIcon(
                    icon = IconCatalog.get(category.icon),
                    tint = MaterialTheme.finance.accent(ColorPalette.resolve(category.color, ColorPalette.defaultFor(category.type))),
                )
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (item.payment != null) InlineMark(AppIcons.Linked, stringResource(R.string.payment_mark))
                    if (item.recurringScheduleId != null) InlineMark(AppIcons.Recurring, stringResource(R.string.recurring_marker))
                }
                if (subtitle.isNotBlank() && !subtitleBelow) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val unsplitIn = item.event?.takeIf { !it.isSplit }
                // The words of a transfer or of a shared bill have no place for them.
                val badges = if (inLine && transferSides == null && (split == null || showShares) && split !is SplitView.Shares) emptyList() else item.tags
                if (badges.isNotEmpty() || unsplitIn != null) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
                        modifier = Modifier.padding(top = FinoraSpacing.xs),
                    ) {
                        if (unsplitIn != null) {
                            TintedBadge(stringResource(R.string.event_mark, unsplitIn.name), MaterialTheme.colorScheme.primary, icon = AppIcons.Event)
                        }
                        badges.take(2).forEach { tag -> FinoraBadge("#${tag.name}") }
                        if (badges.size > 2) FinoraBadge("+${badges.size - 2}")
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                if (transferSides != null) {
                    // A transfer is neither income nor expense: neutral, the received side.
                    AmountText(
                        transferSides.second.money.format(),
                        AmountStyle,
                        MaterialTheme.colorScheme.onSurfaceVariant,
                        animate = false,
                    )
                } else if (split is SplitView.Shares) {
                    // Paid for someone is a debt, not an income: plain.
                    AmountText(shownAmount(split.sum.amountMinor, split.sum.currency, AmountSigns.Both), AmountStyle, MaterialTheme.colorScheme.onSurface, animate = false)
                } else {
                    val amounts = when {
                        shown.payment != null -> listOf(-shown.total)
                        split != null -> listOf(item.payer.money)
                        else -> item.entries.map { it.money }
                    }
                    amounts.forEach { money ->
                        val minor = money.amountMinor
                        val amountText = shownAmount(minor, money.currency, AmountSigns.Both)
                        val color = when {
                            minor > 0 -> MaterialTheme.finance.income
                            minor < 0 -> MaterialTheme.finance.listExpense
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                        AmountText(amountText, AmountStyle, color, animate = false)
                    }
                }
                Text(time, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (subtitleBelow) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = FinoraSize.badge + FinoraSpacing.md),
            )
        }
        if (showShares) {
            when (split) {
                is SplitView.Whole -> BillLines(payers, split.mine, split.shares)
                is SplitView.Apart -> BillLines(payers, null, split.shares)
                is SplitView.Shares -> if (split.shares.size > 1) BillLines(emptyList(), null, split.shares)
                null -> BillLines(payers, null, emptyList())
            }
        }
    }
}

@Composable
private fun NeutralBadge(icon: ImageVector) {
    RoundIcon(
        icon,
        MaterialTheme.colorScheme.onSurfaceVariant,
        container = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

