package com.yehor.finora.data.repo

import com.yehor.finora.data.db.ExpenseShareEntity
import com.yehor.finora.data.db.ExpenseSplitEntity
import com.yehor.finora.data.db.OperationWithDetails
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.event.EventMark
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionEntryView
import com.yehor.finora.domain.operation.TransactionItem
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
        val entries = details.entries.sortedBy { it.id }.map { e ->
            val account = accounts[e.accountId] ?: Account(
                id = e.accountId,
                name = "?",
                currency = CurrencyRegistry.get(e.currencyCode),
                type = AccountType.OTHER,
                icon = null,
                color = null,
                description = null,
                status = AccountStatus.ACTIVE,
                createdAt = 0L,
            )
            TransactionEntryView(account = account, money = Money(e.amountMinor, account.currency))
        }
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
            recurringScheduleId = details.occurrences.firstOrNull()?.scheduleId,
        )
        val split = details.split?.let { mapToSplit(item, it, details.shares) }
        val event = details.purchase?.let { EventMark(it.event.id, it.event.name, isSplit = split != null || it.purchase.onlyMine) }
        return if (split == null && event == null) item else item.copy(split = split, event = event)
    }

    private fun mapToSplit(item: TransactionItem, split: ExpenseSplitEntity, shares: List<ExpenseShareEntity>): ExpenseSplit {
        val total = -item.payer.money
        val mine = Money(split.myShareMinor, total.currency)
        val debts = item.entries.filter { it.money.amountMinor > 0 }.associateBy { it.account.id }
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
                    rate = row.rate?.toBigDecimalOrNull()?.let { rate ->
                        runCatching { LocalDate.parse(row.rateDate) }.getOrNull()?.let { Recorded.AtRate(total.currency, rate, it) }
                    },
                )
            },
        )
    }
}
