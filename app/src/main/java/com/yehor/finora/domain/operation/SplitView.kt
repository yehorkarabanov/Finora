package com.yehor.finora.domain.operation

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.payment.PaymentPart
import com.yehor.finora.domain.split.ExpenseShare

/** What a list shows of a shared expense. */
sealed interface SplitView {
    /** The full amount [paid]: its account is among the chosen ones. */
    data class Whole(val paid: Money, val mine: Money, val shares: List<ExpenseShare>) : SplitView

    /**
     * What the chosen accounts ([payers]) paid of a payment, and chosen debts that are, at least in part, written on an
     * account that isn't chosen. These [shares] are no part of what is [paid] here, so they are not shown as if they were.
     */
    data class Apart(val paid: Money, val mine: Money, val payers: List<PaymentPart>, val shares: List<ExpenseShare>) : SplitView

    /** Only the chosen debts' [shares] of what [payers] paid. */
    data class Shares(val shares: List<ExpenseShare>, val sum: Money, val paid: Money, val payers: List<Account>) : SplitView
}

/** How [item] is shown when only [accountIds] are chosen (none means all); null when it is not a shared expense. */
fun splitView(item: TransactionItem, accountIds: Set<Long>): SplitView? {
    val shown = item.shownFor(accountIds)
    val split = shown.split ?: return null
    if (item.debtsElsewhere(accountIds).isNotEmpty()) return SplitView.Apart(split.total, split.mine, shown.payment?.parts.orEmpty(), split.shares)
    val payers = item.payment?.accounts ?: listOf(item.payer.account)
    val chosen = split.shares.filter { it.account.id in accountIds }
    if (accountIds.isEmpty() || payers.any { it.id in accountIds } || chosen.isEmpty()) return SplitView.Whole(split.total, split.mine, split.shares)
    // Debts in different currencies can only be added up in the expense's one.
    val sameCurrency = chosen.map { it.recorded.currency }.distinct().size == 1
    val sum = chosen.map { if (sameCurrency) it.recorded else it.share }.reduce(Money::plus)
    return SplitView.Shares(chosen, sum, split.total, payers)
}

/**
 * What [item] adds to a day's total: an income, or my part of an expense. Null when it adds nothing: a transfer only
 * moves money, and so does a share of a debt whose expense was paid from an account that is not chosen.
 */
fun dayAmount(item: TransactionItem, accountIds: Set<Long>): Money? = when {
    item.type == OperationType.TRANSFER -> null
    else -> when (val split = splitView(item, accountIds)) {
        null -> if (item.type == OperationType.EXPENSE) -item.shownFor(accountIds).total else item.payer.money
        is SplitView.Whole -> -split.mine
        is SplitView.Apart -> -split.mine
        is SplitView.Shares -> null
    }
}
