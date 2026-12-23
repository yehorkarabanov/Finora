package com.yehor.finora.ui.analytics

import com.yehor.finora.domain.analytics.AccountFigures
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.analytics.ResolvedPeriod
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Money
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class AccountFlow { START, INITIAL, INCOME, PAID_FOR_ACCOUNT, TRANSFERS_IN, EXPENSES, PAID_FOR_OTHERS, TRANSFERS_OUT }

/** START is the unsigned start balance; the rest are signed (expenses, paid for others and transfers out negative). */
data class AccountFlowRow(
    val flow: AccountFlow,
    val money: Money,
    val types: Set<OperationType>,
    /** Shared expenses behind a "paid for" row, else 0. */
    val count: Int = 0,
)

/** Rows in enum order; START always, every other flow only when its amount is non-zero. */
fun accountFlowRows(figures: AccountFigures): List<AccountFlowRow> = buildList {
    fun row(flow: AccountFlow, money: Money, vararg types: OperationType, count: Int = 0) {
        if (flow == AccountFlow.START || money.amountMinor != 0L) add(AccountFlowRow(flow, money, types.toSet(), count))
    }

    row(AccountFlow.START, figures.balanceAtStart)
    row(AccountFlow.INITIAL, figures.initialBalanceInPeriod)
    row(AccountFlow.INCOME, figures.income, OperationType.INCOME)
    row(AccountFlow.PAID_FOR_ACCOUNT, figures.paidForAccount, OperationType.EXPENSE, count = figures.paidForAccountCount)
    row(AccountFlow.TRANSFERS_IN, figures.transfersIn, OperationType.TRANSFER)
    row(AccountFlow.EXPENSES, -figures.expense, OperationType.EXPENSE)
    row(AccountFlow.PAID_FOR_OTHERS, -figures.paidForOthers, OperationType.EXPENSE, count = figures.paidForOthersCount)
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
