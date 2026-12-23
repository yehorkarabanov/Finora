package com.yehor.finora.ui.common

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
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
import com.yehor.finora.designsystem.component.display.TintedBadge
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.icon.IconSize
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.SplitView
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.operation.splitView
import com.yehor.finora.domain.split.ExpenseShare
import com.yehor.finora.ui.accounts.shortAmount
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * One transaction: category-colored round icon, title, "Category · Account" with tag chips, amount and time.
 * Transfers read "A → B" with the sent / received pair. Place it inside a `GroupedCard`; it has no background.
 *
 * A shared expense shows the full amount, with who shared it: every share as a line when [showShares], else in one line
 * instead of the category and account. A purchase of an event that is not split yet has a mark with the event's name. When only debts of it are among the chosen [accountIds], the row shows their shares.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransactionRow(
    item: TransactionItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accountIds: Set<Long> = emptySet(),
    showShares: Boolean = false,
) {
    val split = splitView(item, accountIds)
    val isTransfer = item.type == OperationType.TRANSFER
    val uncategorized = stringResource(R.string.picker_uncategorized)
    val transferLabel = stringResource(R.string.transaction_kind_transfer)
    val timeFormat = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    val time = remember(item.occurredAt) {
        Instant.ofEpochMilli(item.occurredAt).atZone(ZoneId.systemDefault()).format(timeFormat)
    }

    // A transfer has two entries; the source is the negative one, whatever order they are stored in.
    val transferSides = if (isTransfer && item.entries.size == 2) {
        val (a, b) = item.entries
        if (a.money.amountMinor <= b.money.amountMinor) a to b else b to a
    } else {
        null
    }
    val pairDiffers = transferSides != null && !(
        transferSides.first.money.currency.code == transferSides.second.money.currency.code &&
            -transferSides.first.money.amountMinor == transferSides.second.money.amountMinor
        )

    val description = item.description?.takeIf { it.isNotBlank() }
    val title = when {
        transferSides != null -> "${transferSides.first.account.name} → ${transferSides.second.account.name}"
        else -> description ?: item.category?.name ?: if (isTransfer) transferLabel else uncategorized
    }
    val accountName = if (item.entries.isEmpty()) "" else item.payer.account.name
    val subtitle = when {
        transferSides != null -> listOfNotNull(
            description ?: transferLabel,
            if (pairDiffers) "${transferSides.first.money.format().removePrefix("-")} → ${transferSides.second.money.format()}" else null,
        ).joinToString(" · ")
        split is SplitView.Shares -> stringResource(R.string.split_of_total, shortWithSymbol(split.paid), split.payer.name)
        split is SplitView.Whole && !showShares -> stringResource(
            R.string.split_line,
            shortAmount(split.mine.amountMinor, split.mine.currency, signed = false),
            split.shares.joinToString { it.account.name },
        )
        // When there is no description the title already is the category, so don't repeat it.
        description != null -> "${item.category?.name ?: uncategorized} · $accountName"
        else -> accountName
    }

    // What is mine must not be cut to "My…" beside a large amount.
    val subtitleBelow = isLargeText() && (split is SplitView.Shares || (split != null && !showShares))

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
                    if (item.recurringScheduleId != null) {
                        Icon(
                            AppIcons.Recurring,
                            contentDescription = stringResource(R.string.recurring_marker),
                            modifier = Modifier
                                .padding(start = FinoraSpacing.xs)
                                .size(IconSize.Small),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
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
                if (item.tags.isNotEmpty() || unsplitIn != null) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
                        modifier = Modifier.padding(top = FinoraSpacing.xs),
                    ) {
                        if (unsplitIn != null) {
                            TintedBadge(stringResource(R.string.event_mark, unsplitIn.name), MaterialTheme.colorScheme.primary, icon = AppIcons.Event)
                        }
                        item.tags.take(2).forEach { tag -> FinoraBadge("#${tag.name}") }
                        if (item.tags.size > 2) FinoraBadge("+${item.tags.size - 2}")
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
                    AmountText("+" + split.sum.format(), AmountStyle, MaterialTheme.colorScheme.onSurface, animate = false)
                } else {
                    (if (split != null) listOf(item.payer) else item.entries).forEach { entry ->
                        val minor = entry.money.amountMinor
                        val amountText = if (minor > 0) "+${entry.money.format()}" else entry.money.format()
                        val color = when {
                            minor > 0 -> MaterialTheme.finance.income
                            minor < 0 -> MaterialTheme.finance.expense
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
                is SplitView.Whole -> ShareLines(split.mine, split.shares)
                is SplitView.Shares -> if (split.shares.size > 1) ShareLines(null, split.shares)
                null -> Unit
            }
        }
    }
}

/** My share and one line per person, behind a thin bar under the row's icon. */
@Composable
private fun ShareLines(mine: Money?, shares: List<ExpenseShare>) {
    Row(
        Modifier.fillMaxWidth().padding(top = FinoraSpacing.sm).height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
    ) {
        Box(Modifier.width(FinoraSize.badge).fillMaxHeight(), Alignment.Center) {
            Box(Modifier.width(FinoraSize.ring).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
            if (mine != null) ShareLine(stringResource(R.string.split_my_share), mine.format())
            shares.forEach { ShareLine(it.account.name, it.text()) }
        }
    }
}

/** "+60.00 zł"; a share recorded in another currency shows both, so that the lines still add up to the expense. */
private fun ExpenseShare.text(): String =
    if (recorded.currency == share.currency) "+" + share.format() else "${share.format()} → +${recorded.format()}"

@Composable
private fun ShareLine(name: String, amount: String) {
    val nameText: @Composable (Modifier) -> Unit = {
        Text(
            name,
            it,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    val amountText: @Composable () -> Unit = { AmountText(amount, AmountSmallStyle, MaterialTheme.colorScheme.onSurface, animate = false) }
    if (isLargeText()) {
        Column {
            nameText(Modifier)
            amountText()
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
            nameText(Modifier.weight(1f))
            amountText()
        }
    }
}

/** "180 zł": the amount without empty decimals. */
internal fun shortWithSymbol(money: Money): String =
    shortAmount(money.amountMinor, money.currency, signed = false) + " " + money.currency.symbol

@Composable
private fun NeutralBadge(icon: ImageVector) {
    RoundIcon(
        icon,
        MaterialTheme.colorScheme.onSurfaceVariant,
        container = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

