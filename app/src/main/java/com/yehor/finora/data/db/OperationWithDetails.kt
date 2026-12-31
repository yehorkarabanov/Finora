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
    /** The event this expense is a purchase of; of a payment only its first part has one. */
    @Relation(entity = EventPurchaseEntity::class, parentColumn = "id", entityColumn = "operation_id")
    val purchase: PurchaseWithEvent? = null,
    /** The event this transfer belongs to. */
    @Relation(entity = EventTransferEntity::class, parentColumn = "id", entityColumn = "operation_id")
    val transfer: TransferWithEvent? = null,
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
    @Relation(entity = EventPurchaseEntity::class, parentColumn = "operation_id", entityColumn = "operation_id")
    val purchase: PurchaseWithEvent?,
)

data class TransferWithEvent(
    @Embedded val transfer: EventTransferEntity,
    @Relation(parentColumn = "event_id", entityColumn = "id")
    val event: EventEntity,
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
    @Relation(entity = EventTransferEntity::class, parentColumn = "id", entityColumn = "event_id")
    val transfers: List<EventTransferWithDetails>,
    @Relation(parentColumn = "id", entityColumn = "event_id")
    val routes: List<EventRouteEntity>,
)

data class EventTransferWithDetails(
    @Embedded val transfer: EventTransferEntity,
    @Relation(parentColumn = "operation_id", entityColumn = "id")
    val operation: OperationEntity,
    @Relation(parentColumn = "operation_id", entityColumn = "operation_id")
    val entries: List<LedgerEntryEntity>,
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
