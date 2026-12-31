package com.yehor.finora.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.icon.IconSize
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.account.DEBT_ICON
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.payment.PaymentPart
import com.yehor.finora.domain.split.ExpenseShare

/**
 * How one bill was divided, under its row in a list. Two groups with a gap between them, each behind a thin bar under the
 * row's icon: the accounts that paid ([payers], when there are several), then my share and the debts. Every line starts
 * with the icon its account has everywhere else, so a bank card is never taken for a person. The debts of a
 * [isDebtTransfer] say that they are no shares of a bill of mine.
 */
@Composable
internal fun BillLines(
    payers: List<PaymentPart>,
    mine: Money?,
    shares: List<ExpenseShare>,
    modifier: Modifier = Modifier,
    isDebtTransfer: Boolean = false,
) {
    if (payers.isEmpty() && mine == null && shares.isEmpty()) return
    Column(modifier.padding(top = FinoraSpacing.sm), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
        if (payers.isNotEmpty()) {
            LineGroup { payers.forEach { BillLine({ AccountGlyph(it.account) }, it.account.name, bothAmounts(it.share, -it.paid, sign = "")) } }
        }
        if (mine != null || shares.isNotEmpty()) {
            LineGroup {
                if (mine != null) BillLine({ MyGlyph() }, stringResource(R.string.split_my_share), mine.format())
                shares.forEach {
                    val name = if (isDebtTransfer) stringResource(R.string.debt_transfer_line, it.account.name) else it.account.name
                    BillLine({ AccountGlyph(it.account) }, name, bothAmounts(it.share, it.recorded, sign = "+"))
                }
            }
        }
    }
}

/** "+60.00 zł"; [recorded] in another currency than its [share] of the bill shows both, so that the lines still add up. */
private fun bothAmounts(share: Money, recorded: Money, sign: String): String =
    (if (recorded.currency == share.currency) "" else "${share.format()} → ") + sign + recorded.format()

/** Me, as in the split sheet. */
@Composable
private fun MyGlyph() =
    Icon(IconCatalog.get(DEBT_ICON), contentDescription = null, modifier = Modifier.size(IconSize.Small), tint = MaterialTheme.colorScheme.primary)

@Composable
private fun LineGroup(lines: @Composable ColumnScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
        Box(Modifier.width(FinoraSize.badge).fillMaxHeight(), Alignment.Center) {
            Box(Modifier.width(FinoraSize.ring).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs), content = lines)
    }
}

/** The amount never gives way to a long name; at a large text it has a line of its own. */
@Composable
private fun BillLine(icon: @Composable () -> Unit, name: String, amount: String) {
    val amountText: @Composable () -> Unit = { AmountText(amount, AmountSmallStyle, MaterialTheme.colorScheme.onSurface, animate = false) }
    val largeText = isLargeText()
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
            icon()
            Text(
                name,
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!largeText) amountText()
        }
        if (largeText) Box(Modifier.padding(start = IconSize.Small + FinoraSpacing.sm)) { amountText() }
    }
}
