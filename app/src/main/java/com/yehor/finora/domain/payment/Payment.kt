package com.yehor.finora.domain.payment

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.split.ExpenseShare
import com.yehor.finora.domain.split.ExpenseSplit
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.atLatestRate

/** What one account paid of a bill: an expense of its own, [operationId]. */
data class PaymentPart(
    val operationId: Long,
    val account: Account,
    /** In the bill's currency. */
    val share: Money,
    /** In the account's own currency; positive. */
    val paid: Money,
    val rule: ShareRule,
    /** Set only when [paid] was converted. */
    val rate: Recorded.AtRate?,
    /** The debts the app wrote on this part. */
    val split: ExpenseSplit?,
)

/**
 * A bill paid from several accounts, the main one first. [bill] and [accounts] are always the whole payment's; [parts] are
 * the ones to show, so a list filtered by one account has only that account's part here.
 */
data class Payment(val id: Long, val bill: Money, val accounts: List<Account>, val parts: List<PaymentPart>) {

    /** What the shown parts add up to; a single one in its own currency. */
    val total: Money get() = parts.singleOrNull()?.paid ?: Money(parts.sumOf { it.share.amountMinor }, bill.currency)

    /** The payment for editing. It always gives the saved parts for the saved bill, as [ExpenseSplit.toDraft] does. */
    fun toDraft(): PaymentDraft {
        val main = parts.first()
        val others = parts.drop(1).map { ExpenseShare(it.account, it.share, it.paid, it.rule, it.rate) }
        return PaymentDraft(main.account.id, ExpenseSplit(bill, main.share, main.rule, others).toDraft())
    }

    /**
     * The payment for a copy of the expense: without archived accounts and debts, converted at the latest rates. Null when
     * no account in the bill's currency is left: its number must not become one of another currency.
     */
    fun toNewDraft(): PaymentDraft? {
        val allowed = parts.map { it.account }.filter { it.status == AccountStatus.ACTIVE && it.type != AccountType.DEBT }
        val inBillCurrency = allowed.filter { it.currency == bill.currency }.map { it.id }.toSet()
        if (inBillCurrency.isEmpty()) return null
        val draft = toDraft()
        val people = draft.parts.people.filter { person -> allowed.any { it.id == person.accountId } }.map { it.atLatestRate() }
        return draft.copy(parts = SplitDraft(draft.parts.me.takeIf { draft.mainId in inBillCurrency }, people)).normalized(inBillCurrency)
    }
}
