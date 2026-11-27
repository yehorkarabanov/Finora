package com.yehor.finora.ui.analytics

import com.yehor.finora.designsystem.chart.WaterfallKind
import com.yehor.finora.domain.analytics.AccountFigures
import com.yehor.finora.domain.analytics.ResolvedPeriod
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Money
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class AccountFlow { START, INITIAL, INCOME, TRANSFERS_IN, EXPENSES, TRANSFERS_OUT, END }

data class AccountStep(
    val flow: AccountFlow,
    val kind: WaterfallKind,
    val money: Money,
    val types: Set<OperationType>,
)

/** Steps in spec §5 order; INITIAL only when initialBalanceInPeriod != 0. DELTA money is signed (expense/out negative). */
fun accountSteps(figures: AccountFigures): List<AccountStep> = buildList {
    fun step(flow: AccountFlow, kind: WaterfallKind, money: Money, vararg types: OperationType) =
        add(AccountStep(flow, kind, money, types.toSet()))

    step(AccountFlow.START, WaterfallKind.TOTAL, figures.balanceAtStart)
    if (figures.initialBalanceInPeriod.amountMinor != 0L) {
        step(AccountFlow.INITIAL, WaterfallKind.DELTA, figures.initialBalanceInPeriod)
    }
    step(AccountFlow.INCOME, WaterfallKind.DELTA, figures.income, OperationType.INCOME)
    step(AccountFlow.TRANSFERS_IN, WaterfallKind.DELTA, figures.transfersIn, OperationType.TRANSFER)
    step(AccountFlow.EXPENSES, WaterfallKind.DELTA, -figures.expense, OperationType.EXPENSE)
    step(AccountFlow.TRANSFERS_OUT, WaterfallKind.DELTA, -figures.transfersOut, OperationType.TRANSFER)
    step(AccountFlow.END, WaterfallKind.TOTAL, figures.balanceAtEnd)
}

sealed interface HeroLabel {
    data object Now : HeroLabel
    data class On(val date: LocalDate) : HeroLabel
}

/** [HeroLabel.Now] when [today] is inside the period, else the last day of the period. */
fun heroLabel(period: ResolvedPeriod, today: LocalDate): HeroLabel =
    if (today in period.fromDate..period.toDateInclusive) HeroLabel.Now
    else HeroLabel.On(period.toDateInclusive)

/** "d MMM", plus " yyyy" when date.year != today.year. */
fun stepDateLabel(date: LocalDate, today: LocalDate, locale: Locale = Locale.getDefault()): String {
    val pattern = if (date.year == today.year) "d MMM" else "d MMM yyyy"
    return date.format(DateTimeFormatter.ofPattern(pattern, locale))
}
