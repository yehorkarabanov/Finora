package com.yehor.finora.data.db

import androidx.room.Embedded
import androidx.room.Junction
import androidx.room.Relation

data class OperationWithDetails(
    @Embedded val operation: OperationEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "operation_id",
    )
    val entries: List<LedgerEntryEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = OperationTagEntity::class,
            parentColumn = "operation_id",
            entityColumn = "tag_id",
        ),
    )
    val tags: List<TagEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "operation_id",
    )
    val occurrences: List<RecurringOccurrenceEntity> = emptyList(),
    @Relation(parentColumn = "id", entityColumn = "operation_id")
    val split: ExpenseSplitEntity? = null,
    @Relation(parentColumn = "id", entityColumn = "operation_id")
    val shares: List<ExpenseShareEntity> = emptyList(),
)

data class TagWithUsageRow(
    @Embedded val tag: TagEntity,
    val usageCount: Int,
)

data class SummaryRow(
    val currencyCode: String,
    val incomeMinor: Long,
    val expenseMinor: Long,
    val paidForOthersMinor: Long,
    val paidForDebtsMinor: Long,
    val operationCount: Int,
)
