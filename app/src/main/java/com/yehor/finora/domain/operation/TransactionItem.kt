package com.yehor.finora.domain.operation

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.event.EventMark
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.payment.Payment
import com.yehor.finora.domain.split.ExpenseSplit
import com.yehor.finora.domain.tag.Tag

data class TransactionEntryView(
    val account: Account,
    val money: Money, // signed
)

data class TransactionItem(
    val id: Long,
    val type: OperationType,
    val occurredAt: Long,
    val description: String?,
    val category: Category?,
    val categoryPath: List<Category>,
    val tags: List<Tag>,
    val entries: List<TransactionEntryView>,
    val createdAt: Long,
    val updatedAt: Long,
    val recurringScheduleId: Long? = null,
    /** Set when the expense is shared with other people. */
    val split: ExpenseSplit? = null,
    /** Set when several accounts paid the expense. The item is the whole payment then, whichever part it was read by. */
    val payment: Payment? = null,
    /** Set when the expense is a purchase of an event. */
    val event: EventMark? = null,
    /** The event for which the app moved a debt from one person to another; the transfer is that move. */
    val movedIn: String? = null,
) {
    /**
     * The account an expense was paid from, or an income came to; a shared expense has the debts' entries besides. Of a
     * payment it is the main account with its part only: see [total].
     */
    val payer: TransactionEntryView
        get() = entries.firstOrNull { type == OperationType.EXPENSE && it.money.amountMinor < 0 } ?: entries.first()

    /** The full amount of an expense or income, positive. */
    val total: Money get() = payment?.total ?: payer.money.let { if (it.amountMinor < 0) -it else it }

    /** Someone I owe paid, for other people too: their debts went through me. See [com.yehor.finora.domain.split.DebtTransfer]. */
    val isDebtTransfer: Boolean
        get() = split != null && payment == null && payer.account.type == AccountType.DEBT
}

data class CurrencySummary(
    val currency: Currency,
    val income: Money,
    /** My share of the expenses. */
    val expense: Money,
    val operationCount: Int,
    /** The other people's part of them, in the expenses' currency. */
    val paidForOthers: Money = Money.zero(currency),
    /** Shares of the chosen debts in expenses whose paying account isn't chosen, in the debts' currency. */
    val paidForDebts: Money = Money.zero(currency),
)
