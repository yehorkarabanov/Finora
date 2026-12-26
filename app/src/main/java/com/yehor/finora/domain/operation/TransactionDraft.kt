package com.yehor.finora.domain.operation

import com.yehor.finora.domain.payment.PartWrite
import com.yehor.finora.domain.split.SplitWrite

enum class TransactionKind { INCOME, EXPENSE }

data class TransactionDraft(
    val kind: TransactionKind,
    val accountId: Long,
    val amountMinor: Long, // positive magnitude in account's currency
    val categoryId: Long?,
    val occurredAt: Long,
    val description: String?,
    val tagIds: Set<Long> = emptySet(),
    val newTagNames: List<String> = emptyList(),
    /** Other people's shares of an expense; null for an ordinary one. */
    val split: SplitWrite? = null,
    /**
     * What each account pays when there are several, the main one first. Then [amountMinor] is the whole bill, and the
     * shares are those of the parts, not [split].
     */
    val parts: List<PartWrite> = emptyList(),
)
