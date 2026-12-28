package com.yehor.finora.ui.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.chart.LinePart
import com.yehor.finora.designsystem.chart.WaveChart
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.widget.AccountSquare
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.nothing.dots.DotLine
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.money.Money
import com.yehor.finora.ui.analytics.signedMoney

/** [items] by rows of [columns]; the last row has what is left. */
internal fun <T> squareRows(items: List<T>, columns: Int): List<List<T>> = items.chunked(columns)

/** The total on a card: how many accounts are in it, their shares as one line of dots, and what is left out. */
@Composable
internal fun AccountsTotalCard(
    state: AccountsUiState,
    valuation: ValuationCardState,
    onOpenTypes: () -> Unit,
    onRestore: () -> Unit,
    sum: Modifier = Modifier,
) {
    GroupedCard(Modifier.fillMaxWidth().padding(bottom = FinoraSpacing.sm)) {
        Column(Modifier.fillMaxWidth().padding(FinoraSpacing.lg)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(FinoraSpacing.sm), Alignment.CenterVertically) {
                Overline(stringResource(R.string.accounts_total_bar, state.totalCurrency(valuation)), Modifier.weight(1f))
                AccountsCount(valuation)
            }
            Spacer(Modifier.height(FinoraSpacing.sm))
            Box(sum) { TotalAmount(valuation, onOpenTypes, FigureSize.Hero) }
            val parts = shareColors(state).map { (id, share, color) -> LinePart(id, share.toDouble(), color) }
            if (parts.isNotEmpty()) DotLine(parts, Modifier.padding(vertical = FinoraSpacing.sm))
            TotalNotes(valuation, onRestore)
        }
    }
}

/** Accounts as squares, two in a row; the last one has the row to itself when their number is odd. One under another in large text. */
@Composable
internal fun AccountSquares(
    items: List<AccountWithBalance>,
    trends: Map<Long, AccountTrend>,
    onOpen: (Long) -> Unit,
    onStartReorder: (() -> Unit)?,
    mark: (Account) -> Modifier = { Modifier },
) {
    val columns = if (isLargeText()) 1 else 2
    Column(verticalArrangement = Arrangement.spacedBy(WidgetGap)) {
        squareRows(items, columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(WidgetGap)) {
                row.forEach { item ->
                    key(item.account.id) { Square(item, trends[item.account.id], onOpen, onStartReorder, Modifier.weight(1f).then(mark(item.account))) }
                }
            }
        }
    }
}

@Composable
private fun Square(item: AccountWithBalance, trend: AccountTrend?, onOpen: (Long) -> Unit, onHold: (() -> Unit)?, modifier: Modifier) {
    val account = item.account
    val tint = accountTint(account)
    AccountSquare(
        icon = IconCatalog.get(account.icon),
        tint = tint,
        name = account.name,
        spoken = spokenAccount(item, trend),
        onClick = { onOpen(account.id) },
        modifier = modifier,
        onLongClick = onHold,
        onLongClickLabel = if (onHold != null) stringResource(R.string.accounts_reorder) else null,
        change = { AccountChangeText(trend?.monthChange, account.currency) },
        thread = { place ->
            val points = trend?.sparkline.orEmpty()
            // Its room stays, so nothing moves when the series arrives.
            Box(place) { if (points.size >= 2) WaveChart(points, Modifier.matchParentSize(), sparkline = true, color = tint, label = { "" }) }
        },
    ) {
        val scheme = MaterialTheme.colorScheme
        when (val balance = item.balance) {
            Balance.Overflow -> Text(stringResource(R.string.accounts_balance_overflow), style = MaterialTheme.typography.bodySmall, color = scheme.error)
            is Balance.Value -> AmountText(
                balance.money.toShownString(),
                MaterialTheme.typography.titleLarge,
                if (balance.money.amountMinor < 0) MaterialTheme.finance.negative else scheme.onSurface,
                animate = false,
                symbol = balance.money.currency.symbol,
                tail = scheme.onSurfaceVariant,
            )
        }
    }
}

/** "Card, bank, 4218.40 $, −612.30 $ this month". */
@Composable
private fun spokenAccount(item: AccountWithBalance, trend: AccountTrend?): String {
    val account = item.account
    val locale = LocalConfiguration.current.locales[0]
    val balance = when (val balance = item.balance) {
        Balance.Overflow -> stringResource(R.string.accounts_balance_overflow)
        is Balance.Value -> balance.money.format()
    }
    val change = trend?.monthChange?.takeIf { it != 0L }?.let { stringResource(R.string.account_detail_this_month, signedMoney(Money(it, account.currency))) }
    return listOfNotNull(account.name, stringResource(account.type.labelRes()).lowercase(locale), balance, change).joinToString()
}
