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
    /** The event this expense is a purchase of. */
    @Relation(entity = EventPurchaseEntity::class, parentColumn = "id", entityColumn = "operation_id")
    val purchase: PurchaseWithEvent? = null,
)

data class PurchaseWithEvent(
    @Embedded val purchase: EventPurchaseEntity,
    @Relation(parentColumn = "event_id", entityColumn = "id")
    val event: EventEntity,
)

data class EventPurchaseWithDetails(
    @Embedded val purchase: EventPurchaseEntity,
    @Relation(parentColumn = "id", entityColumn = "purchase_id")
    val shares: List<EventShareEntity>,
    @Relation(entity = OperationEntity::class, parentColumn = "operation_id", entityColumn = "id")
    val operation: OperationWithDetails?,
    @Relation(entity = OperationEntity::class, parentColumn = "expense_id", entityColumn = "id")
    val expense: OperationWithDetails?,
)

data class EventWithDetails(
    @Embedded val event: EventEntity,
    @Relation(parentColumn = "id", entityColumn = "event_id")
    val people: List<EventPersonEntity>,
    @Relation(entity = EventPurchaseEntity::class, parentColumn = "id", entityColumn = "event_id")
    val purchases: List<EventPurchaseWithDetails>,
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
