package com.yehor.finora.ui.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.yehor.finora.R
import com.yehor.finora.designsystem.chart.WaveChart
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.FinoraBadge
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.TileIconShape
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.widget.FigureTile
import com.yehor.finora.designsystem.component.widget.WidgetRow
import com.yehor.finora.designsystem.component.widget.widgetFigure
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.account.AccountDetail
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.money.AmountSigns
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.money.shownAmount
import com.yehor.finora.ui.analytics.signedMoney
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** What the account is, its balance in dots, the last weeks as a board of dots, and the owner's note about it. */
@Composable
internal fun AccountBalanceCard(detail: AccountDetail, archived: Boolean, trend: AccountTrend) = GroupedCard(Modifier.fillMaxWidth()) {
    val account = detail.account
    val tint = accountTint(account)
    Column(Modifier.fillMaxWidth().padding(FinoraSpacing.lg), Arrangement.spacedBy(FinoraSpacing.lg)) {
        Row(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(IconCatalog.get(account.icon), tint, shape = TileIconShape)
            Overline(stringResource(R.string.account_detail_kind, stringResource(account.type.labelRes()), account.currency.code), Modifier.weight(1f))
            if (archived) FinoraBadge(stringResource(R.string.account_status_archived))
        }
        val spoken = (detail.balance as? Balance.Value)?.let { "${stringResource(R.string.account_detail_balance)}, ${it.money.format()}" }
        Box(if (spoken == null) Modifier else Modifier.clearAndSetSemantics { contentDescription = spoken }) {
            AccountBalanceAmount(detail.balance, MaterialTheme.typography.headlineLarge, Modifier.shrinkToFit(), figure = FigureSize.Hero)
        }
        if (trend.sparkline.size >= 2) {
            WaveChart(
                values = trend.sparkline,
                modifier = Modifier.fillMaxWidth().height(Dimens.Accounts.DottedTrendHeight),
                color = tint,
                label = { Money(trend.sparkline[it], account.currency).format() },
            )
        }
        account.description?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** What this month has changed, and beside it what the account began with. */
@Composable
internal fun AccountFigures(detail: AccountDetail, monthChange: Long?) {
    val currency = detail.account.currency
    val locale = LocalConfiguration.current.locales[0]
    val none = stringResource(R.string.analytics_none)
    val opening = detail.openingBalance
    WidgetRow(
        start = {
            DatedFigure(
                stringResource(R.string.account_detail_month),
                monthChange?.let { shownAmount(it, currency, AmountSigns.Both, symbol = false) } ?: none,
                DateTimeFormatter.ofPattern("LLLL", locale).format(LocalDate.now()).replaceFirstChar { it.titlecase(locale) },
                spoken = stringResource(R.string.account_detail_this_month, monthChange?.let { signedMoney(Money(it, currency)) } ?: none),
                dot = when {
                    // Lending money is not income, and being repaid is not a loss.
                    monthChange == null || monthChange == 0L || detail.account.type == AccountType.DEBT -> null
                    monthChange > 0 -> MaterialTheme.finance.income
                    else -> MaterialTheme.finance.negative
                },
            )
        },
        end = {
            DatedFigure(
                stringResource(R.string.account_detail_start),
                opening?.money?.toShownString() ?: none,
                opening?.let { formatDate(it.occurredAt) }.orEmpty(),
                spoken = if (opening == null) {
                    stringResource(R.string.account_detail_no_initial_balance)
                } else {
                    stringResource(R.string.account_detail_initial_balance, formatDate(opening.occurredAt), opening.money.format())
                },
            )
        },
    )
}

/** A figure with the [date] it is of. The date has its line even when it is empty, so two figures side by side stand level. */
@Composable
private fun DatedFigure(label: String, figure: String, date: String, spoken: String, dot: Color? = null) = FigureTile(
    label,
    dot = dot,
    spoken = spoken,
    below = {
        Text(
            date,
            Modifier.padding(top = FinoraSpacing.sm).widgetFigure(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    },
) {
    MainFigure(figure, FigureSize.Pair, AmountStyle, MaterialTheme.colorScheme.onSurface)
}
