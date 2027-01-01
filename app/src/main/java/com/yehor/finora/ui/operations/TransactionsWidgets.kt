package com.yehor.finora.ui.operations

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.chart.LinePart
import com.yehor.finora.designsystem.chart.PartsLine
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.FigureMotion
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.display.figureAir
import com.yehor.finora.designsystem.component.display.labelDot
import com.yehor.finora.designsystem.component.layout.FigureCard
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.AmountHeroStyle
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.OverlineStyle
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.mark
import com.yehor.finora.domain.money.AmountSigns
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.money.shownAmount
import com.yehor.finora.domain.operation.CurrencySummary
import com.yehor.finora.ui.accounts.NotIncludedLine
import com.yehor.finora.ui.accounts.formatDate
import com.yehor.finora.ui.analytics.capitalized
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

// The history of a look with widgets: the totals over the list, and a day as the top of its card.

/** What the totals say in one currency; [converted] when rates were needed for it. */
internal data class HeaderSums(val currency: Currency, val income: Long, val expense: Long, val net: Long, val converted: Boolean)

/** The currencies that have income or expenses at all. */
private fun List<CurrencySummary>.moving() = filter { it.income.amountMinor != 0L || it.expense.amountMinor != 0L }

/** One currency stays itself, several are what [converted] makes of them; null when that has no figure. */
internal fun headerSums(summary: List<CurrencySummary>, converted: ConvertedSummary?, display: Currency?): HeaderSums? {
    val moving = summary.moving()
    if (moving.size > 1) {
        val net = converted?.net ?: return null
        val income = converted.income ?: return null
        val expense = converted.expense ?: return null
        val rated = listOf(net, income, expense).any { it.basis.usesConversion }
        return HeaderSums(net.currency, income.amountMinor, expense.amountMinor, net.amountMinor, rated)
    }
    val only = moving.singleOrNull() ?: summary.firstOrNull()
    val currency = only?.currency ?: display ?: return null
    val income = only?.income?.amountMinor ?: 0
    val expense = only?.expense?.amountMinor ?: 0
    return HeaderSums(currency, income, expense, income - expense, converted = false)
}

/**
 * The totals over the list: of what the filter matches, or without one of the current [month]. The net large, then a line of
 * income against expenses with both under it; when there is only one of them the net has said it. Nothing for a filter with
 * neither, e.g. of transfers.
 */
@Composable
internal fun SummaryWidget(state: TransactionsUiState, month: MonthSummary?, modifier: Modifier = Modifier) {
    val filtered = state.filter.isActive
    val shownMonth = month.takeIf { !filtered }
    val summary = if (filtered) state.summary else shownMonth?.summary
    if (summary == null || (filtered && summary.isEmpty())) {
        Spacer(modifier)
        return
    }
    val converted = if (filtered) state.convertedSummary else shownMonth?.converted
    val sums = headerSums(summary, converted, if (filtered) state.displayCurrency else shownMonth?.display)
    val locale = LocalConfiguration.current.locales[0]
    val count = summary.sumOf { it.operationCount }
    FigureCard(modifier) {
        Ends(Modifier.semantics(mergeDescendants = true) { heading() }) {
            Overline(shownMonth?.month?.shownName(locale) ?: stringResource(R.string.transactions_filter_total), quiet = true)
            Overline(pluralStringResource(R.plurals.analytics_operations, count, count), quiet = true)
        }
        if (sums == null) {
            Text(
                stringResource(R.string.valuation_unavailable),
                Modifier.padding(top = FinoraSpacing.sm),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            MainFigure(
                shownAmount(sums.net, sums.currency, AmountSigns.Both, converted = sums.converted, symbol = false),
                FigureSize.Hero,
                AmountHeroStyle,
                MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = FinoraSpacing.xs).figureAir().shrinkToFit(),
                symbol = sums.currency.symbol,
                motion = FigureMotion.Value,
            )
            if (sums.income > 0 && sums.expense > 0) IncomeAgainstExpenses(sums)
        }
        val moving = summary.moving()
        val lines = moving.size > 1 || summary.any { it.paidForOthers.amountMinor > 0 || it.paidForDebts.amountMinor > 0 }
        if (lines) {
            Column(Modifier.padding(top = FinoraSpacing.md), Arrangement.spacedBy(FinoraSpacing.xs)) {
                if (moving.size > 1) moving.forEach { CurrencyLine(it) }
                summary.forEach { PaidForLines(it, state, inset = 0.dp) }
            }
        }
        if (converted != null && moving.size > 1) {
            if (converted.outdated) {
                Text(
                    stringResource(R.string.valuation_outdated, formatDate(converted.oldestFetchedAt)),
                    Modifier.padding(top = FinoraSpacing.xs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            NotIncludedLine(converted.excluded)
        }
    }
}

private fun YearMonth.shownName(locale: Locale) = DateTimeFormatter.ofPattern("LLLL", locale).format(this).capitalized(locale)

/** Two things at the ends of a line, or under each other when they do not fit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Ends(modifier: Modifier = Modifier, content: @Composable () -> Unit) = FlowRow(
    modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
) { content() }

@Composable
private fun IncomeAgainstExpenses(sums: HeaderSums) {
    val income = MaterialTheme.finance.income
    val expense = MaterialTheme.mark
    PartsLine(
        listOf(LinePart("income", sums.income.toDouble(), income), LinePart("expense", sums.expense.toDouble(), expense)),
        Modifier.padding(top = FinoraSpacing.xs),
        play = true,
    )
    Ends(Modifier.padding(top = FinoraSpacing.md)) {
        Side(stringResource(R.string.transactions_summary_income_label), sums.income, sums, income, Alignment.Start)
        Side(stringResource(R.string.transactions_summary_expense_label), sums.expense, sums, expense, Alignment.End)
    }
}

@Composable
private fun Side(label: String, minor: Long, sums: HeaderSums, dot: Color, align: Alignment.Horizontal) {
    Column(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(FinoraSpacing.xs), align) {
        Overline(label, Modifier.labelDot(dot, OverlineStyle), quiet = true)
        AmountText(
            shownAmount(minor, sums.currency, converted = sums.converted), AmountStyle, MaterialTheme.colorScheme.onSurface,
            Modifier.shrinkToFit(), animate = false,
        )
    }
}

/** "USD   +2 660.00 $ · −1 420.00 $": what one of several currencies had. */
@Composable
private fun CurrencyLine(summary: CurrencySummary) {
    val sums = listOf(summary.income.amountMinor, -summary.expense.amountMinor).filter { it != 0L }
    Ends(Modifier.semantics(mergeDescendants = true) {}) {
        Text(summary.currency.code, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AmountText(
            sums.joinToString(" · ") { shownAmount(it, summary.currency, AmountSigns.LongMinus) }, AmountSmallStyle, MaterialTheme.colorScheme.onSurface,
            Modifier.shrinkToFit(), animate = false,
        )
    }
}

/**
 * The top of a day's card: its number in dots as wide as the icons under it, the month and the weekday beside it, and what the
 * day came to ([net], if that can be said) at the end. Today has a mark. With [onClick] it opens something, and an arrow says so.
 */
@Composable
internal fun DayFigure(date: LocalDate, net: Money?, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val locale = LocalConfiguration.current.locales[0]
    val scheme = MaterialTheme.colorScheme
    val today = LocalDate.now()
    val month = DateTimeFormatter.ofPattern(if (date.year == today.year) "LLL" else "LLL yyyy", locale).format(date).replace(".", "").capitalized(locale)
    val weekday = when (date) {
        today -> stringResource(R.string.transactions_day_today)
        today.minusDays(1) -> stringResource(R.string.transactions_day_yesterday)
        else -> DateTimeFormatter.ofPattern("EEEE", locale).format(date).capitalized(locale)
    }
    val sum = net?.let { shownAmount(it.amountMinor, it.currency, AmountSigns.LongMinus) }
    val spoken = listOfNotNull(weekday, "${date.dayOfMonth} $month", sum).joinToString()
    val amount = @Composable { if (sum != null) AmountText(sum, AmountSmallStyle, scheme.onSurfaceVariant, Modifier.shrinkToFit(), animate = false) }
    val below = isLargeText()
    Row(
        modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClickLabel = stringResource(R.string.transactions_jump), role = Role.Button, onClick = onClick) else Modifier)
            .clearAndSetSemantics {
                heading()
                contentDescription = spoken
            }
            .padding(FinoraSpacing.md),
        // The month stands over the titles of the entries.
        Arrangement.spacedBy(FinoraSpacing.sm),
        Alignment.CenterVertically,
    ) {
        MainFigure(date.dayOfMonth.toString(), FigureSize.Step, AmountStyle, scheme.onSurface, Modifier.widthIn(min = FinoraSize.badge + FinoraSpacing.xs))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
                Text(month, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1)
                if (onClick != null) Icon(AppIcons.Expand, contentDescription = null, Modifier.size(IconSize.Small), tint = scheme.onSurfaceVariant)
            }
            val small = MaterialTheme.typography.bodySmall
            val dot = if (date == today) Modifier.labelDot(MaterialTheme.mark, small, FinoraSpacing.xs) else Modifier
            Text(weekday, dot, style = small, color = scheme.onSurfaceVariant, maxLines = 1)
            if (below) amount()
        }
        if (!below) amount()
    }
}
