package com.yehor.finora.ui.data

import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.tag.TagMatchMode

/** The three export types, in pill order. */
val ExportTypes: List<OperationType> = listOf(OperationType.EXPENSE, OperationType.INCOME, OperationType.TRANSFER)

/** Empty set means every type is included. */
fun isTypeOn(types: Set<OperationType>, type: OperationType): Boolean =
    types.isEmpty() || type in types

/**
 * Spec §6.3: off from "all" → the other two; turning the third on → empty (all);
 * the last one on stays on.
 */
fun toggleType(types: Set<OperationType>, type: OperationType): Set<OperationType> {
    if (types.isEmpty()) return ExportTypes.toSet() - type
    if (type in types) {
        val next = types - type
        return if (next.isEmpty()) types else next
    }
    val next = types + type
    return if (next.containsAll(ExportTypes)) emptySet() else next
}

/** Removing the last account returns to "all accounts" (empty), never [TransactionFilter.NO_ACCOUNT]. */
fun TransactionFilter.removeAccount(id: Long): TransactionFilter {
    if (id !in accountIds) return this
    return copy(accountIds = accountIds - id)
}

fun TransactionFilter.removeCategory(id: Long): TransactionFilter =
    copy(
        categoryIds = categoryIds - id,
        exactCategoryIds = exactCategoryIds - id,
    )

fun TransactionFilter.removeUncategorized(): TransactionFilter =
    copy(includeUncategorized = false)

/** Removing the last tag resets the match mode to [TagMatchMode.ANY]. */
fun TransactionFilter.removeTag(id: Long): TransactionFilter {
    val next = tagIds - id
    return copy(
        tagIds = next,
        tagMode = if (next.isEmpty()) TagMatchMode.ANY else tagMode,
    )
}

fun TransactionFilter.clearPeriod(): TransactionFilter =
    copy(from = null, toExclusive = null)
