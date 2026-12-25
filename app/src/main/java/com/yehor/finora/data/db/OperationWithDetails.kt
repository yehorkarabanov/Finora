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
    /** Set when this expense is a part of a payment from several accounts. */
    @Relation(entity = PaymentPartEntity::class, parentColumn = "id", entityColumn = "operation_id")
    val part: PartWithPayment? = null,
)

/** A part with all the parts of its payment, itself included, in no particular order. */
data class PartWithPayment(
    @Embedded val part: PaymentPartEntity,
    @Relation(entity = PaymentPartEntity::class, parentColumn = "payment_id", entityColumn = "payment_id")
    val parts: List<PartWithDetails>,
)

/** What a part adds to the joined payment; the rest is the same in every part. Room allows no way back to [OperationWithDetails]. */
data class PartWithDetails(
    @Embedded val part: PaymentPartEntity,
    @Relation(parentColumn = "operation_id", entityColumn = "operation_id")
    val entries: List<LedgerEntryEntity>,
    @Relation(parentColumn = "operation_id", entityColumn = "operation_id")
    val split: ExpenseSplitEntity?,
    @Relation(parentColumn = "operation_id", entityColumn = "operation_id")
    val shares: List<ExpenseShareEntity>,
    @Relation(parentColumn = "operation_id", entityColumn = "operation_id")
    val occurrences: List<RecurringOccurrenceEntity>,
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
