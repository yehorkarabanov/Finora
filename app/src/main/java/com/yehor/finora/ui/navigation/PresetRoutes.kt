package com.yehor.finora.ui.navigation

import com.yehor.finora.domain.capture.PaymentSuggestion
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.FilterCodec
import com.yehor.finora.domain.operation.FilterScope
import com.yehor.finora.domain.operation.RepeatSource
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.ui.operations.EditorMode

/** History preset for [filter]. An empty filter opens the plain list. */
fun TransactionsPreset.Companion.of(filter: TransactionFilter): TransactionsPreset =
    TransactionsPreset(FilterCodec.encode(filter))

fun TransactionsPreset.Companion.forAccount(id: Long): TransactionsPreset =
    of(FilterScope.preset(accountId = id, tagId = null, categoryId = null))

fun TransactionsPreset.Companion.forTag(id: Long): TransactionsPreset =
    of(FilterScope.preset(accountId = null, tagId = id, categoryId = null))

fun TransactionsPreset.Companion.forCategory(id: Long): TransactionsPreset =
    of(FilterScope.preset(accountId = null, tagId = null, categoryId = id))

/** The filter this preset opens with. */
fun TransactionsPreset.initialFilter(): TransactionFilter = FilterCodec.decode(filter)

/** CSV export prefilled with [filter]. */
fun DataCsv.Companion.of(filter: TransactionFilter = TransactionFilter()): DataCsv = DataCsv(FilterCodec.encode(filter))

/** The form of a transaction opened from a list; a transfer opens on the Transfer tab. */
fun TransactionItem.editRoute(): FinoraRoute =
    TransactionEdit(id, kind = if (type == OperationType.TRANSFER) EditorMode.TRANSFER else null)

/** The form that duplicates [source], on the tab matching its type. */
fun repeatLastRoute(source: RepeatSource): TransactionNew {
    val mode = when (source.type) {
        OperationType.EXPENSE -> EditorMode.EXPENSE
        OperationType.INCOME -> EditorMode.INCOME
        OperationType.TRANSFER -> EditorMode.TRANSFER
        OperationType.OPENING_BALANCE -> error("opening balances are not repeatable")
    }
    return TransactionNew(mode, duplicateOf = source.operationId)
}

/** The new-transaction form filled in from a payment. */
fun PaymentSuggestion.formRoute(): TransactionNew =
    TransactionNew(if (kind == TransactionKind.INCOME) EditorMode.INCOME else EditorMode.EXPENSE, suggestionId = id)
