package com.yehor.finora.ui.analytics

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.SegmentedPill
import com.yehor.finora.designsystem.component.layout.bleed
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.component.navigation.TopBarBleed
import com.yehor.finora.designsystem.component.sheet.DateRangeResult
import com.yehor.finora.designsystem.component.sheet.RangeWheelsSheet
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.AmountHeroStyle
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.WordmarkStyle
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.ui.common.AccountsPill
import com.yehor.finora.ui.common.AccountsSheet
import com.yehor.finora.ui.common.dateRange
import com.yehor.finora.ui.navigation.LocalOpenMore
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "FINORA" wordmark and the round ⋯ that opens the More sheet. No search on Home. */
@Composable
internal fun HomeTopBar(modifier: Modifier = Modifier) {
    Row(modifier
        .bleed(TopBarBleed)
        .fillMaxWidth()
        .padding(top = FinoraSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.app_name).uppercase(),
            style = WordmarkStyle,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .padding(start = FinoraSpacing.sm)
                .semantics { heading() },
        )
        RoundIconButton(AppIcons.NavMore, stringResource(R.string.nav_more), LocalOpenMore.current)
    }
}

/** Days | Months, the period chip (opens the range wheels) and, with several accounts, the account filter. */
@Composable
internal fun HomePeriodControls(
    period: HomePeriod,
    today: LocalDate,
    earliest: LocalDate?,
    accounts: List<Account>,
    accountLayout: AccountLayout,
    excludedAccountIds: Set<Long>,
    onMode: (HomeMode) -> Unit,
    onRange: (YearMonth, YearMonth) -> Unit,
    onAccountsChange: (Set<Long>) -> Unit,
) {
    var showRange by rememberSaveable { mutableStateOf(false) }
    var showAccounts by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
        SegmentedPill(
            options = listOf(stringResource(R.string.home_days), stringResource(R.string.home_months)),
            selected = period.mode.ordinal,
            onSelect = { onMode(HomeMode.entries[it]) },
        )
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterPill(
                homeChipLabel(period),
                active = false,
                onClick = { showRange = true },
                trailingIcon = AppIcons.Dropdown,
                onClickLabel = stringResource(R.string.range_title),
            )
            if (accounts.size > 1) {
                AccountsPill(accounts, excludedAccountIds, onClick = { showAccounts = true })
            }
        }
    }

    if (showAccounts) {
        AccountsSheet(
            accounts = accounts,
            layout = accountLayout,
            excluded = excludedAccountIds,
            onChange = onAccountsChange,
            onDismiss = { showAccounts = false },
        )
    }

    if (showRange) {
        val current = HomePeriod.current(period.mode, today)
        val quick = stringResource(if (period.mode == HomeMode.DAYS) R.string.period_this_month else R.string.period_this_year)
        RangeWheelsSheet(
            initial = DateRangeResult.Months(period.from, period.sheetTo(today)),
            today = today,
            earliest = earliest,
            quickOptions = listOf(
                quick to {
                    showRange = false
                    onRange(current.from, current.to)
                },
            ),
            onConfirm = { result ->
                if (result is DateRangeResult.Months) {
                    showRange = false
                    onRange(result.from, result.to)
                }
            },
            onDismiss = { showRange = false },
        )
    }
}

/** "NET IN NOVEMBER", big net (mint ≥ 0, red < 0, "≈" when converted) and the "In · Out" pill. */
@Composable
internal fun HomeHero(period: HomePeriod, today: LocalDate, chart: HomeChart?, onOpenTransactions: () -> Unit) {
    val finance = MaterialTheme.finance
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Overline(homeHeroLabel(period, today), Modifier.shrinkToFit(), heading = true)
        val net = chart?.net
        val estimate = net?.estimate?.takeIf { !net.overflowed }
        if (estimate == null) {
            Text(
                cellText(net),
                style = AmountHeroStyle,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(top = FinoraSpacing.xs),
            )
        } else {
            val color = if (estimate.amountMinor >= 0) finance.income else finance.negative
            AmountText(
                heroNumber(estimate, chart.currencyApprox),
                style = AmountHeroStyle,
                color = color,
                modifier = Modifier.padding(top = FinoraSpacing.xs).shrinkToFit(),
                symbol = estimate.currency.symbol,
            )
        }
        // Always there, so the chart below does not jump when the figures arrive.
        Box(Modifier.heightIn(min = FinoraSpacing.xs + FinoraSize.touch)) {
            if (chart != null) {
                val inText = cellText(chart.income)
                val outText = cellText(chart.expense)
                val line = stringResource(R.string.home_in_out, inText, outText)
                val styled = buildAnnotatedString {
                    append(line)
                    val inAt = line.indexOf(inText)
                    if (inAt >= 0) addStyle(SpanStyle(color = finance.income), inAt, inAt + inText.length)
                    val outAt = line.lastIndexOf(outText)
                    if (outAt >= 0) addStyle(SpanStyle(color = finance.negative), outAt, outAt + outText.length)
                }
                val inOutInteraction = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .padding(top = FinoraSpacing.xs)
                        .heightIn(min = FinoraSize.touch)
                        .clickable(
                            interactionSource = inOutInteraction,
                            indication = null,
                            role = Role.Button,
                            onClickLabel = stringResource(R.string.home_open_transactions),
                            onClick = onOpenTransactions
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        styled,
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier
                            .shrinkToFit()
                            .pressScale(inOutInteraction)
                            .clip(PillShape)
                            .background(scheme.primary.copy(alpha = FinoraAlpha.SOFT), PillShape)
                            .indication(inOutInteraction, LocalIndication.current)
                            .padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.sm),
                    )
                }
            }
        }
    }
}

/** "+1240.00" / "−310.50", prefixed "≈ " when converted. The currency symbol is drawn separately. */
internal fun heroNumber(estimate: Estimate, approx: Boolean): String {
    val value = BigDecimal.valueOf(estimate.amountMinor, estimate.currency.scale).abs().toPlainString()
    val sign = when {
        estimate.amountMinor > 0 -> "+"
        estimate.amountMinor < 0 -> "−"
        else -> ""
    }
    return (if (approx) "≈ " else "") + sign + value
}

private enum class HomeSpan { MONTH, YEAR, RANGE }

private fun HomePeriod.span(): HomeSpan = when {
    monthCount == 1 -> HomeSpan.MONTH
    from.year == to.year && from.monthValue == 1 && to.monthValue == 12 -> HomeSpan.YEAR
    else -> HomeSpan.RANGE
}

private fun rangeText(period: HomePeriod, locale: Locale): String {
    val short = DateTimeFormatter.ofPattern("LLL yyyy", locale)
    return dateRange(
        period.from.format(short).capitalized(locale),
        period.to.format(short).capitalized(locale)
    )
}

/** Chip text: "November 2026", "2026" or "Nov 2025 – Feb 2026". */
@Composable
internal fun homeChipLabel(period: HomePeriod): String {
    val locale = LocalConfiguration.current.locales[0]
    return when (period.span()) {
        HomeSpan.MONTH -> monthYearName(period.from.atDay(1), locale)
        HomeSpan.YEAR -> period.from.year.toString()
        HomeSpan.RANGE -> rangeText(period, locale)
    }
}

/** Hero label: "NET IN NOVEMBER" (year added when not the current one), "NET IN 2026", "NET · NOV 2025 – FEB 2026". */
@Composable
internal fun homeHeroLabel(period: HomePeriod, today: LocalDate): String {
    val locale = LocalConfiguration.current.locales[0]
    return when (period.span()) {
        HomeSpan.MONTH -> {
            val pattern = if (period.from.year == today.year) "LLLL" else "LLLL yyyy"
            stringResource(R.string.home_net_in, period.from.format(DateTimeFormatter.ofPattern(pattern, locale)))
        }
        HomeSpan.YEAR -> stringResource(R.string.home_net_in, period.from.year.toString())
        HomeSpan.RANGE -> stringResource(R.string.home_net_range, rangeText(period, locale))
    }
}
