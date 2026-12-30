package com.yehor.finora.ui.recurring

import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.widgets
import com.yehor.finora.domain.analytics.UpcomingItem
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionKind
import java.time.LocalDate

// Reusable building blocks of the recurring screens (design system 5.1 / 5.3 / 5.5).

/** Circle in the kind container color with the Income / Expense arrow. */
@Composable
internal fun RecurringKindBadge(kind: TransactionKind, size: Dp, modifier: Modifier = Modifier) {
    val income = kind == TransactionKind.INCOME
    val finance = MaterialTheme.finance
    RoundIcon(
        if (income) AppIcons.Income else AppIcons.Expense,
        if (income) finance.income else finance.expense,
        modifier,
        size,
        container = if (income) finance.incomeContainer else finance.expenseContainer,
    )
}

@Composable
internal fun recurringSignedAmountColor(kind: TransactionKind): Color =
    if (kind == TransactionKind.INCOME) MaterialTheme.finance.income else MaterialTheme.finance.listExpense

/** Out and in totals (minor units) of the [items] due within [today]..[today] + 30 days, inclusive. */
fun nextThirtyDays(items: List<UpcomingItem>, today: LocalDate): Pair<Long, Long> {
    val last = today.plusDays(30)
    var out = 0L
    var income = 0L
    items.forEach { item ->
        if (item.date < today || item.date > last) return@forEach
        if (item.schedule.kind == TransactionKind.INCOME) income += item.schedule.money.amountMinor
        else out += item.schedule.money.amountMinor
    }
    return out to income
}

/** Out / in of the next 30 days; one entry per currency because the schedule amounts are in their account currency. */
data class ThirtyDayTotals(val out: Money, val income: Money)

fun nextThirtyDaysByCurrency(items: List<UpcomingItem>, today: LocalDate): List<ThirtyDayTotals> =
    items.groupBy { it.schedule.money.currency }.map { (currency, group) ->
        val (out, income) = nextThirtyDays(group, today)
        ThirtyDayTotals(Money(out, currency), Money(income, currency))
    }.sortedBy { it.out.currency.code }

/** The [totals] of one currency, and what each of the days from today to 30 days ahead brings: null for nothing, the larger of the two for both. */
data class ThirtyDays(val totals: ThirtyDayTotals, val days: List<TransactionKind?>)

fun thirtyDaysByCurrency(items: List<UpcomingItem>, today: LocalDate): List<ThirtyDays> =
    nextThirtyDaysByCurrency(items, today).map { totals ->
        val byDay = items.filter { it.schedule.money.currency == totals.out.currency }.groupBy { it.date }
        ThirtyDays(
            totals,
            (0L..30L).map { ahead ->
                byDay[today.plusDays(ahead)]?.groupBy({ it.schedule.kind }, { it.schedule.money.amountMinor })?.maxBy { it.value.sum() }?.key
            },
        )
    }

/** Whether the schedules are drawn as widgets: days as dots, and the times of a payment as circles. */
internal val recurringInWidgets: Boolean
    @Composable @ReadOnlyComposable get() = MaterialTheme.widgets
