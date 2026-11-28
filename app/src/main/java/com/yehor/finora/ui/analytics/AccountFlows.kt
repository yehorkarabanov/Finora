package com.yehor.finora.ui.analytics

import com.yehor.finora.designsystem.chart.WaterfallKind
import com.yehor.finora.domain.analytics.AccountFigures
import com.yehor.finora.domain.analytics.Measure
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

/** START is the unsigned start balance; the rest are signed (expenses and transfers out negative). */
data class AccountFlowRow(
    val flow: AccountFlow,
    val money: Money,
    val types: Set<OperationType>,
)

/** Rows in enum order; START always, every other flow only when its amount is non-zero. Never emits END. */
fun accountFlowRows(figures: AccountFigures): List<AccountFlowRow> = buildList {
    fun row(flow: AccountFlow, money: Money, vararg types: OperationType) {
        if (flow == AccountFlow.START || money.amountMinor != 0L) add(AccountFlowRow(flow, money, types.toSet()))
    }

    row(AccountFlow.START, figures.balanceAtStart)
    row(AccountFlow.INITIAL, figures.initialBalanceInPeriod)
    row(AccountFlow.INCOME, figures.income, OperationType.INCOME)
    row(AccountFlow.TRANSFERS_IN, figures.transfersIn, OperationType.TRANSFER)
    row(AccountFlow.EXPENSES, -figures.expense, OperationType.EXPENSE)
    row(AccountFlow.TRANSFERS_OUT, -figures.transfersOut, OperationType.TRANSFER)
}

val AccountFlow.categoryMeasure: Measure?
    get() = when (this) {
        AccountFlow.INCOME -> Measure.INCOME
        AccountFlow.EXPENSES -> Measure.EXPENSE
        else -> null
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
