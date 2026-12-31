package com.yehor.finora.ui.operations

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.WarningLine
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.ShelfContentInset
import com.yehor.finora.designsystem.component.list.ShelfRow
import com.yehor.finora.designsystem.component.list.ShelfValue
import com.yehor.finora.designsystem.component.receipt.DetailsGroup
import com.yehor.finora.designsystem.component.receipt.GroupPart
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.money.withThousands
import com.yehor.finora.domain.split.ResolvedShare
import com.yehor.finora.domain.split.ResolvedSplit
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.ui.common.NBSP
import com.yehor.finora.ui.common.shortNumber
import com.yehor.finora.ui.common.shortWithSymbol

/**
 * A form's row for a divided bill, by people or by accounts: the [value] ("my share 60 zł", "2 accounts"), who has how
 * much in [parts], and under it what stops the save and what deserves a look, so the sheet doesn't have to be opened to
 * find out. It can't be opened while [onOpen] is null. [lines] says more about each part than [parts] can, in its place.
 * On a receipt it is a group under [heading] with a row for each of [group]; while there is nothing to divide, [parts] says why.
 */
@Composable
internal fun BillShelfRow(
    icon: ImageVector,
    label: String,
    value: String,
    parts: String,
    errors: List<String>,
    warnings: List<String>,
    onOpen: (() -> Unit)?,
    heading: String,
    group: List<GroupPart>,
    lines: (@Composable () -> Unit)? = null,
) = DetailsGroup(
    title = heading,
    parts = group.ifEmpty { listOf(GroupPart(value, "")) },
    onOpen = onOpen,
    notes = { BillLines(lines = if (group.isEmpty()) ({ BillNote(parts) }) else null, errors, warnings) },
) {
    // Beside a large label there is no room for the value.
    val largeText = isLargeText()
    ShelfRow(
        icon = { RoundIcon(icon, MaterialTheme.colorScheme.primary) },
        label = label,
        onClick = onOpen,
        supporting = listOfNotNull(value.takeIf { largeText }, parts.takeIf { lines == null }).filter { it.isNotEmpty() }.joinToString("\n").ifEmpty { null },
        trailing = { if (!largeText) ShelfValue(value) },
        below = { BillLines(lines, errors, warnings) },
    )
}

@Composable
private fun BillNote(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** One part of a bill as a row names it: the [share] of the bill, and what the account pays or gets when that is known. */
internal data class NamedPart(val name: String, val share: Money, val recorded: Money? = null)

internal fun ResolvedShare.named(names: Map<Long, String>) = NamedPart(names[accountId].orEmpty(), share, recorded)

/** "Denys 80 · Anna 50", without those who have nothing. */
internal fun partsText(parts: List<NamedPart>): String = parts.filter { it.share.amountMinor > 0 }.joinToString(" · ", transform = ::partText)

/**
 * "Denys 80"; with an account in another currency "Main card 33.50 € → 36.41 $", so that a bare number is always the
 * bill's currency. A line never breaks between a name and its amount.
 */
internal fun partText(part: NamedPart): String {
    val (name, share, recorded) = part
    if (recorded == null || recorded.currency == share.currency) return "$name$NBSP${shortNumber(share)}"
    return "$name$NBSP" + bothAmounts(share, recorded)
}

private fun bothAmounts(share: Money, recorded: Money): String =
    listOf(share, recorded).joinToString("$NBSP→ ") { shortWithSymbol(it).replace(" ", NBSP.toString()) }

/** The same part as a row of its own, where there is room for the whole amount. */
internal fun groupPart(part: NamedPart, note: (@Composable () -> Unit)? = null): GroupPart {
    val (name, share, recorded) = part
    return GroupPart(name, if (recorded == null || recorded.currency == share.currency) share.format() else bothAmounts(share, recorded), note)
}

@Composable
private fun BillLines(lines: (@Composable () -> Unit)?, errors: List<String>, warnings: List<String>) {
    if (lines == null && errors.isEmpty() && warnings.isEmpty()) return
    Column(Modifier.padding(start = ShelfContentInset, top = FinoraSpacing.xs), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
        lines?.invoke()
        errors.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        warnings.forEach { WarningLine(it) }
    }
}

/** What stops the save: [tooMuch] with the excess, or [missing] with the name of who needs an amount. */
@Composable
internal fun billErrors(split: ResolvedSplit, names: Map<Long, String>, @StringRes tooMuch: Int, @StringRes missing: Int): List<String> = buildList {
    split.excess?.let { add(stringResource(tooMuch, it.format())) }
    split.missingAmount?.let { add(stringResource(missing, names[it.accountId].orEmpty())) }
}

/** A typed [share] that was meant for another bill: another amount, or the same number in another currency. */
@Composable
private fun staleShare(name: String, share: Money, rule: ShareRule?): String {
    if (rule !is ShareRule.Exact || rule.total.currency == share.currency) {
        return stringResource(R.string.split_not_recalculated, name, shortWithSymbol(share))
    }
    val typed = "${rule.amount.toPlainString().withThousands()} ${rule.total.currency.symbol}"
    return stringResource(R.string.split_currency_changed, name, typed, shortWithSymbol(share))
}

/** What was typed by hand and is out of date; [first] is the name of the first part. */
@Composable
internal fun billWarnings(split: ResolvedSplit, first: String, names: Map<Long, String>): List<String> = buildList {
    if (split.mineStale) add(staleShare(first, split.mine, split.myRule))
    split.people.forEach { share ->
        val name = names[share.accountId].orEmpty()
        if (share.shareStale) add(staleShare(name, share.share, share.rule))
        val recorded = share.recorded
        if (share.recordedStale && recorded != null) add(stringResource(R.string.split_not_recalculated, name, shortWithSymbol(recorded)))
    }
}
