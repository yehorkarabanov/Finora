package com.yehor.finora.domain.operation

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Currency

/** A filter and sort that are valid for the current accounts, categories and tags. */
data class NormalizedFilter(
    val filter: TransactionFilter,
    val sort: TransactionSort,
    val scopeCurrency: Currency?,
    /** True when an amount range was removed because it no longer has a single scope currency. */
    val amountRangeDropped: Boolean,
)

object FilterScope {

    /** History filter preset from the optional navigation arguments. */
    fun preset(
        accountId: Long?,
        tagId: Long?,
        categoryId: Long?,
        types: Set<OperationType> = emptySet(),
    ): TransactionFilter = TransactionFilter(
        types = types,
        accountIds = setOfNotNull(accountId),
        tagIds = setOfNotNull(tagId),
        categoryIds = setOfNotNull(categoryId),
    )

    /**
     * Prunes ids of deleted entities and drops an amount range that has no matching scope currency.
     * Idempotent.
     */
    fun normalize(
        filter: TransactionFilter,
        sort: TransactionSort,
        accounts: List<Account>,
        existingCategoryIds: Set<Long>,
        existingTagIds: Set<Long>,
    ): NormalizedFilter {
        val pruned = pruneMissing(
            filter = filter,
            existingAccountIds = accounts.map { it.id }.toSet(),
            existingCategoryIds = existingCategoryIds,
            existingTagIds = existingTagIds,
        )
        val scope = scopeCurrency(pruned, accounts)
        val amount = pruned.amount
        val dropAmount = amount != null && amount.currency.code != scope?.code
        return NormalizedFilter(
            filter = if (dropAmount) pruned.copy(amount = null) else pruned,
            sort = sort,
            scopeCurrency = scope,
            amountRangeDropped = dropAmount,
        )
    }

    /** Selected categories plus all their descendants, or only the selected ones when [TransactionFilter.categoryExact] or in [TransactionFilter.exactCategoryIds]. */
    fun categoryClosure(filter: TransactionFilter, tree: CategoryTree): Set<Long> =
        if (filter.categoryExact) {
            filter.categoryIds
        } else {
            filter.categoryIds.flatMap { id ->
                if (id in filter.exactCategoryIds) {
                    setOf(id)
                } else {
                    tree.descendantIds(id) + id
                }
            }.toSet()
        }

    fun scopeCurrency(filter: TransactionFilter, accounts: List<Account>): Currency? {
        val relevant = if (filter.accountIds.isEmpty()) {
            accounts
        } else {
            accounts.filter { it.id in filter.accountIds }
        }
        val distinctCurrencies = relevant.map { it.currency }.distinct()
        return if (distinctCurrencies.size == 1) distinctCurrencies.single() else null
    }

    fun pruneMissing(
        filter: TransactionFilter,
        existingAccountIds: Set<Long>,
        existingCategoryIds: Set<Long>,
        existingTagIds: Set<Long>,
    ): TransactionFilter {
        val categoryIds = filter.categoryIds.filter { it in existingCategoryIds }.toSet()
        val exactCategoryIds = filter.exactCategoryIds.filter { it in categoryIds }.toSet()
        // "No account" is an explicit choice (every account deselected), not a missing id to drop.
        val accountIds = if (filter.accountIds == TransactionFilter.NO_ACCOUNT) {
            filter.accountIds
        } else {
            filter.accountIds.filter { it in existingAccountIds }.toSet()
        }
        return filter.copy(
            accountIds = accountIds,
            categoryIds = categoryIds,
            exactCategoryIds = exactCategoryIds,
            // "Direct only" means nothing without a category.
            categoryExact = filter.categoryExact && categoryIds.isNotEmpty(),
            tagIds = filter.tagIds.filter { it in existingTagIds }.toSet(),
        )
    }
}
