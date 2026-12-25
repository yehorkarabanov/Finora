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
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.split.ResolvedSplit
import com.yehor.finora.ui.common.NBSP
import com.yehor.finora.ui.common.isLargeText
import com.yehor.finora.ui.common.shortNumber
import com.yehor.finora.ui.common.shortWithSymbol

/**
 * A form's row for a divided bill, by people or by accounts: the [value] ("my share 60 zł", "2 accounts"), who has how
 * much in [parts], and under it what stops the save and what deserves a look, so the sheet doesn't have to be opened to
 * find out. It can't be opened while [onOpen] is null. [lines] says more about each part than [parts] can, in its place.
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
    lines: (@Composable () -> Unit)? = null,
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

/** "Denys 80 · Anna 50", without those who have nothing. A line never breaks between a name and its amount. */
internal fun partsText(parts: List<Pair<String, Money>>): String =
    parts.filter { (_, money) -> money.amountMinor > 0 }.joinToString(" · ") { (name, money) -> partText(name, money) }

internal fun partText(name: String, money: Money): String = "$name$NBSP${shortNumber(money)}"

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

/** What was typed by hand and is out of date; [first] is the name of the first part. */
@Composable
internal fun billWarnings(split: ResolvedSplit, first: String, names: Map<Long, String>): List<String> = buildList {
    if (split.mineStale) add(stringResource(R.string.split_not_recalculated, first, shortWithSymbol(split.mine)))
    split.people.forEach { share ->
        val name = names[share.accountId].orEmpty()
        if (share.shareStale) add(stringResource(R.string.split_not_recalculated, name, shortWithSymbol(share.share)))
        val recorded = share.recorded
        if (share.recordedStale && recorded != null) add(stringResource(R.string.split_not_recalculated, name, shortWithSymbol(recorded)))
    }
}
