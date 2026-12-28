package com.yehor.finora.ui.split

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.yehor.finora.designsystem.chart.LinePart
import com.yehor.finora.designsystem.chart.PartsLine
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.split.ResolvedSplit
import com.yehor.finora.ui.common.ColorPalette

/** The key of my part, which has no account. */
private const val ME = "me"

/** One part per share of a bill, in the bill's currency, the first row first; without an amount yet it has no part. */
internal fun partsOf(split: ResolvedSplit, colorOf: (Long?) -> Color): List<LinePart> {
    val shares = listOf(null to split.mine) + split.people.filter { it.recorded != null }.map { it.accountId to it.share }
    val taken = shares.filter { it.second.amountMinor > 0 }
    // More than the bill was given away: the parts show who got how much of what there is.
    val fits = minOf(1.0, split.total.amountMinor / taken.sumOf { it.second.amountMinor.toDouble() }.coerceAtLeast(1.0))
    return taken.map { (id, share) -> LinePart(id ?: ME, share.amountMinor * fits, colorOf(id)) }
}

/** The parts of a divided bill as one line over its list, as they are being typed. [accountOf] is null for me, and gets null for the first row. */
@Composable
internal fun BillLine(split: ResolvedSplit, modifier: Modifier = Modifier, accountOf: (Long?) -> Account?) {
    val finance = MaterialTheme.finance
    val me = MaterialTheme.colorScheme.onSurface
    val parts = partsOf(split) { id -> accountOf(id)?.let { finance.accent(ColorPalette.resolve(it.color, ColorPalette.ACCOUNT_DEFAULT)) } ?: me }
    PartsLine(
        parts,
        modifier.padding(horizontal = FinoraSpacing.xs).padding(top = FinoraSpacing.xs, bottom = FinoraSpacing.md),
        whole = split.total.amountMinor.toDouble(),
    )
}
