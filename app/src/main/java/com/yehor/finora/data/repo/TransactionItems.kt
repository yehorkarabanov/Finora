package com.yehor.finora.data.repo

import com.yehor.finora.data.db.ExpenseShareEntity
import com.yehor.finora.data.db.ExpenseSplitEntity
import com.yehor.finora.data.db.LedgerEntryEntity
import com.yehor.finora.data.db.OperationWithDetails
import com.yehor.finora.data.db.PartWithPayment
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.event.EventMark
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionEntryView
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.operation.joinedPayment
import com.yehor.finora.domain.payment.PaymentPart
import com.yehor.finora.domain.split.ExpenseShare
import com.yehor.finora.domain.split.ExpenseSplit
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.shareRuleOf
import com.yehor.finora.domain.tag.Tag
import java.time.LocalDate

/** Turns stored operations into [TransactionItem]s, with the accounts and categories of one moment. */
internal class TransactionItems(accounts: List<Account>, categories: List<Category>) {
    val tree = CategoryTree(categories)
    private val accounts = accounts.associateBy { it.id }

    fun of(details: OperationWithDetails): TransactionItem {
        val op = details.operation
        val category = op.categoryId?.let(tree::category)
        val categoryPath = if (category != null) tree.ancestorsOf(category.id) + category else emptyList()
        val tags = details.tags
            .map { Tag(it.id, it.name, it.color, it.createdAt) }
            .sortedBy { it.name.lowercase() }
        val entries = details.entries.sortedBy { it.id }.map(::entry)
        val payment = details.part
        val item = TransactionItem(
            id = op.id,
            type = op.type,
            occurredAt = op.occurredAt,
            description = op.description,
            category = category,
            categoryPath = categoryPath,
            tags = tags,
            entries = entries,
            createdAt = op.createdAt,
            updatedAt = op.updatedAt,
            recurringScheduleId = (payment?.parts?.flatMap { it.occurrences } ?: details.occurrences).firstOrNull()?.scheduleId,
            movedIn = details.transfer?.takeIf { it.transfer.isMove }?.event?.name,
        )
        val whole = when {
            payment != null -> item.joinedPayment(payment.part.paymentId, parts(payment))
            details.split != null -> item.copy(split = split(entries, details.split, details.shares))
            else -> item
        }
        // Of a payment only the first part is in the event, whichever one it was read by.
        val purchase = (if (payment == null) details.purchase else payment.parts.firstNotNullOfOrNull { it.purchase }) ?: return whole
        return whole.copy(event = EventMark(purchase.event.id, purchase.event.name, isSplit = whole.split != null || purchase.purchase.onlyMine))
    }

    private fun parts(payment: PartWithPayment): List<PaymentPart> {
        val sorted = payment.parts.sortedBy { it.part.position }
        val entries = sorted.map { part -> part.entries.sortedBy { it.id }.map(::entry) }
        fun paidIn(part: List<TransactionEntryView>) = part.first { it.money.amountMinor < 0 }
        val currency = paidIn(entries.first()).account.currency
        val bill = Money(sorted.sumOf { it.part.shareMinor }, currency)
        return sorted.mapIndexed { i, details ->
            val paid = paidIn(entries[i])
            val row = details.part
            val share = Money(row.shareMinor, currency)
            PaymentPart(
                operationId = row.operationId,
                account = paid.account,
                share = share,
                paid = -paid.money,
                rule = shareRuleOf(row.rule, share, bill),
                rate = rate(currency, row.rate, row.rateDate),
                split = details.split?.let { split(entries[i], it, details.shares, bill = currency) },
            )
        }
    }

    private fun entry(entry: LedgerEntryEntity): TransactionEntryView {
        val account = accounts[entry.accountId] ?: Account(
            id = entry.accountId,
            name = "?",
            currency = CurrencyRegistry.get(entry.currencyCode),
            type = AccountType.OTHER,
            icon = null,
            color = null,
            description = null,
            status = AccountStatus.ACTIVE,
            createdAt = 0L,
        )
        return TransactionEntryView(account = account, money = Money(entry.amountMinor, account.currency))
    }

    /** The saved rate of an amount that was converted from [from]; null for a typed one. */
    private fun rate(from: Currency, rate: String?, date: String?): Recorded.AtRate? {
        val value = rate?.toBigDecimalOrNull() ?: return null
        return runCatching { LocalDate.parse(date) }.getOrNull()?.let { Recorded.AtRate(from, value, it) }
    }

    /**
     * The shares written on one expense, whose [entries] are the paying account's and the debts'; [bill] is the currency of
     * the payment it is a part of. Once it is on its own, what was converted from another bill's currency counts as typed.
     */
    private fun split(entries: List<TransactionEntryView>, split: ExpenseSplitEntity, shares: List<ExpenseShareEntity>, bill: Currency? = null): ExpenseSplit {
        val total = -entries.first { it.money.amountMinor < 0 }.money
        val mine = Money(split.myShareMinor, total.currency)
        val debts = entries.filter { it.money.amountMinor > 0 }.associateBy { it.account.id }
        return ExpenseSplit(
            total = total,
            mine = mine,
            myRule = split.myRule?.let { shareRuleOf(it, mine, total) },
            shares = shares.sortedBy { it.position }.mapNotNull { row ->
                val debt = debts[row.accountId] ?: return@mapNotNull null
                val share = Money(row.shareMinor, total.currency)
                ExpenseShare(
                    account = debt.account,
                    share = share,
                    recorded = debt.money,
                    rule = shareRuleOf(row.rule, share, total),
                    rate = if (row.billShareMinor != null && bill == null) null else rate(bill ?: total.currency, row.rate, row.rateDate),
                    billShare = if (bill == null || bill == total.currency) null else row.billShareMinor?.let { Money(it, bill) },
                )
            },
        )
    }
}
