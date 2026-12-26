package com.yehor.finora.domain.operation

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.payment.Payment
import com.yehor.finora.domain.payment.PaymentPart
import com.yehor.finora.domain.split.ExpenseShare
import com.yehor.finora.domain.split.ExpenseSplit
import com.yehor.finora.domain.split.ShareRule

/** One part of a payment as the whole payment: [parts] are all of them, the main account first. */
fun TransactionItem.joinedPayment(paymentId: Long, parts: List<PaymentPart>): TransactionItem {
    val bill = Money(parts.sumOf { it.share.amountMinor }, parts.first().share.currency)
    return copy(id = parts.first().operationId).showing(Payment(paymentId, bill, parts.map { it.account }, parts))
}

/**
 * The item as a list filtered by [accountIds] shows it: of a payment only the chosen accounts' parts. A chosen debt comes
 * along even when it is written on a part that isn't shown. With only debts chosen, or no account, it is the whole payment.
 */
fun TransactionItem.shownFor(accountIds: Set<Long>): TransactionItem {
    val payment = payment ?: return this
    val chosen = payment.parts.filter { it.account.id in accountIds }
    if (chosen.isEmpty() || chosen.size == payment.parts.size) return this
    return showing(payment.copy(parts = chosen), debtsElsewhere(accountIds))
}

/** The shares of chosen debts that are written on accounts which aren't chosen, while another one of the payment is. */
internal fun TransactionItem.debtsElsewhere(accountIds: Set<Long>): List<ExpenseShare> {
    val (chosen, others) = payment?.parts.orEmpty().partition { it.account.id in accountIds }
    if (chosen.isEmpty()) return emptyList()
    return others.flatMap { it.split?.shares.orEmpty() }.filter { it.account.id in accountIds }
}

private fun TransactionItem.showing(payment: Payment, moreDebts: List<ExpenseShare> = emptyList()): TransactionItem = copy(
    entries = payment.parts.flatMap { part ->
        listOf(TransactionEntryView(part.account, -part.paid)) + part.split?.shares.orEmpty().map { TransactionEntryView(it.account, it.recorded) }
    } + moreDebts.map { TransactionEntryView(it.account, it.recorded) },
    split = payment.joinedSplit(moreDebts),
    payment = payment,
)

/** The debts of the shown parts, one share per person however many parts they are written on. */
private fun Payment.joinedSplit(moreDebts: List<ExpenseShare>): ExpenseSplit? {
    val written = parts.flatMap { it.split?.shares.orEmpty() }.map { it.sharedIn(total.currency) }
    val shares = written + moreDebts
    if (shares.isEmpty()) return null
    val mine = total - written.fold(Money.zero(total.currency)) { sum, share -> sum + share.share }
    return ExpenseSplit(
        total = total,
        mine = mine,
        // A typed amount belongs to the whole, not to one of its parts.
        myRule = parts.firstNotNullOfOrNull { it.split }?.myRule?.let { if (it is ShareRule.Exact) ShareRule.exact(mine, total) else it },
        shares = shares.groupBy(ExpenseShare::account).map { (account, pieces) -> joinedShare(account, pieces, total) },
    )
}

/** The share in [currency]: that of the account that paid it, or the bill's one. */
private fun ExpenseShare.sharedIn(currency: Currency): ExpenseShare =
    if (share.currency == currency || billShare == null) this else copy(share = billShare, billShare = null)

private fun joinedShare(account: Account, pieces: List<ExpenseShare>, total: Money): ExpenseShare {
    // Pieces paid in different currencies only add up in the bill's one.
    val sameCurrency = pieces.distinctBy { it.share.currency }.size == 1
    val share = pieces.map { if (sameCurrency) it.share else it.billShare ?: it.share }.reduce(Money::plus)
    val first = pieces.first()
    return ExpenseShare(
        account = account,
        share = share,
        recorded = pieces.map { it.recorded }.reduce(Money::plus),
        rule = if (first.rule is ShareRule.Exact) ShareRule.exact(share, total) else first.rule,
        rate = first.rate,
    )
}
