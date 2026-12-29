package com.yehor.finora.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.recurring.OccurrenceStatus
import com.yehor.finora.domain.recurring.RecurrenceUnit
import com.yehor.finora.domain.recurring.ScheduleStatus

@Entity(tableName = "currency")
data class CurrencyEntity(
    @PrimaryKey val code: String,
    val scale: Int,
    val symbol: String,
    val name: String,
)

/**
 * The unique index on `(id, currency_code)` is the parent key of the composite foreign key on
 * `ledger_entry`, which makes entry currency always equal account currency.
 */
@Entity(
    tableName = "account",
    foreignKeys = [
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["currency_code"],
        ),
    ],
    indices = [
        Index(value = ["id", "currency_code"], unique = true),
        Index(value = ["currency_code"]),
    ],
)
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    val type: String,
    val icon: String?,
    val color: Long?,
    val description: String?,
    val status: AccountStatus,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(defaultValue = "0") val position: Int = 0,
)

@Entity(
    tableName = "category",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["parent_id"],
        ),
    ],
    indices = [Index(value = ["parent_id"])],
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val icon: String?,
    val color: Long?,
    val type: CategoryType,
    @ColumnInfo(name = "parent_id") val parentId: Long?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    /** Stable key of a seeded default category (see DefaultCategories); null for user categories. */
    @ColumnInfo(name = "seed_key") val seedKey: String? = null,
    /** 0-based display order among siblings (same type and parent). */
    @ColumnInfo(defaultValue = "0") val position: Int = 0,
)

@Entity(tableName = "tag", indices = [Index(value = ["name"], unique = true)])
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: Long?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/**
 * `opening_account_id` is set if and only if [type] is [OperationType.OPENING_BALANCE]. Its unique
 * index allows at most one opening balance per account (SQLite permits many NULLs).
 */
@Entity(
    tableName = "operation",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["opening_account_id"],
        ),
    ],
    indices = [
        Index(value = ["type", "occurred_at"]),
        Index(value = ["category_id", "occurred_at"]),
        Index(value = ["opening_account_id"], unique = true),
        Index(value = ["occurred_at", "id"]),
    ],
)
data class OperationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: OperationType,
    @ColumnInfo(name = "occurred_at") val occurredAt: Long,
    @ColumnInfo(name = "category_id") val categoryId: Long?,
    val description: String?,
    @ColumnInfo(name = "opening_account_id") val openingAccountId: Long?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/**
 * `occurred_at` is a denormalized copy of the parent operation's `occurred_at`, kept so the
 * covering index can answer balance-over-time queries without a join. It must always match.
 *
 * Indexes (v4, index audit 2026-11-21):
 * - `(account_id, occurred_at, amount_minor)` covers balances and per-account series.
 * - `(operation_id, account_id, currency_code, amount_minor)` is the FK index and also covers
 *   every join and `EXISTS` from `operation`, so aggregates never read the table row.
 * - `(occurred_at)` serves period filters that have no account, such as the accounts overview.
 */
@Entity(
    tableName = "ledger_entry",
    foreignKeys = [
        ForeignKey(
            entity = OperationEntity::class,
            parentColumns = ["id"],
            childColumns = ["operation_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id", "currency_code"],
            childColumns = ["account_id", "currency_code"],
        ),
    ],
    indices = [
        Index(value = ["account_id", "occurred_at", "amount_minor"]),
        Index(value = ["operation_id", "account_id", "currency_code", "amount_minor"]),
        Index(value = ["occurred_at"]),
    ],
)
data class LedgerEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "operation_id") val operationId: Long,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "occurred_at") val occurredAt: Long,
)

/**
 * An expense shared with other people. The ledger has the full amount on the paying account and one entry per debt;
 * this row has what counts as my spending, in the expense's currency. [myRule] is null when I am not in the split.
 */
@Entity(
    tableName = "expense_split",
    foreignKeys = [
        ForeignKey(
            entity = OperationEntity::class,
            parentColumns = ["id"],
            childColumns = ["operation_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ExpenseSplitEntity(
    @PrimaryKey @ColumnInfo(name = "operation_id") val operationId: Long,
    @ColumnInfo(name = "my_share_minor") val myShareMinor: Long,
    @ColumnInfo(name = "my_rule") val myRule: String?,
)

/**
 * One person's share in the expense's currency and how it was set ([rule]). What the debt got is the ledger entry on
 * [accountId]; [rate] and [rateDate] are set only when that amount was converted, from the currency of the bill. That is
 * the expense's one, except on a part of a payment whose account has another: only there [billShareMinor] is set.
 */
@Entity(
    tableName = "expense_share",
    primaryKeys = ["operation_id", "account_id"],
    foreignKeys = [
        ForeignKey(
            entity = ExpenseSplitEntity::class,
            parentColumns = ["operation_id"],
            childColumns = ["operation_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
        ),
    ],
    indices = [Index(value = ["account_id"])],
)
data class ExpenseShareEntity(
    @ColumnInfo(name = "operation_id") val operationId: Long,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "share_minor") val shareMinor: Long,
    val rule: String,
    val rate: String?,
    @ColumnInfo(name = "rate_date") val rateDate: String?,
    /** 0-based order in the split. */
    val position: Int,
    /** The share in the currency of the payment's bill. */
    @ColumnInfo(name = "bill_share_minor") val billShareMinor: Long? = null,
)

/**
 * One account's part of a bill paid from several accounts. Every part is an ordinary expense; this row only ties it to the
 * others. [paymentId] is the id the first part's operation had when the payment was made, [shareMinor] is in the bill's
 * currency, which is the first part's one. What the account paid is the ledger entry; [rate] and [rateDate] are set only
 * when that amount was converted.
 */
@Entity(
    tableName = "payment_part",
    foreignKeys = [
        ForeignKey(
            entity = OperationEntity::class,
            parentColumns = ["id"],
            childColumns = ["operation_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["payment_id", "position"])],
)
data class PaymentPartEntity(
    @PrimaryKey @ColumnInfo(name = "operation_id") val operationId: Long,
    @ColumnInfo(name = "payment_id") val paymentId: Long,
    @ColumnInfo(name = "share_minor") val shareMinor: Long,
    val rule: String,
    val rate: String?,
    @ColumnInfo(name = "rate_date") val rateDate: String?,
    /** Order in the payment; the lowest one is the main account. */
    val position: Int,
)

/**
 * Purchases of several people that are split later. [code] ties an AI's answer to the event it was asked about. With
 * [fewestTransfers] debts are moved between its people, so that fewer payments are left (see [EventTransferEntity]).
 */
@Entity(tableName = "event")
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val code: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "fewest_transfers", defaultValue = "0") val fewestTransfers: Boolean = false,
)

/**
 * A transfer that belongs to an event: a repayment, or with [isMove] a debt that the app moved from one person to another.
 * Who it is between is said by its accounts, so one that is edited or deleted elsewhere needs nothing here.
 */
@Entity(
    tableName = "event_transfer",
    foreignKeys = [
        ForeignKey(
            entity = OperationEntity::class,
            parentColumns = ["id"],
            childColumns = ["operation_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = EventEntity::class,
            parentColumns = ["id"],
            childColumns = ["event_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["event_id"])],
)
data class EventTransferEntity(
    @PrimaryKey @ColumnInfo(name = "operation_id") val operationId: Long,
    @ColumnInfo(name = "event_id") val eventId: Long,
    @ColumnInfo(name = "is_move") val isMove: Boolean = false,
)

/**
 * Someone who takes part in an event, besides me. They are only a name until a split gives them a debt ([accountId]);
 * [name] and [color] are what the debt will get.
 */
@Entity(
    tableName = "event_person",
    foreignKeys = [
        ForeignKey(
            entity = EventEntity::class,
            parentColumns = ["id"],
            childColumns = ["event_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["event_id", "account_id"], unique = true),
        Index(value = ["account_id"]),
    ],
)
data class EventPersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "event_id") val eventId: Long,
    val name: String,
    val color: Long,
    @ColumnInfo(name = "account_id") val accountId: Long?,
    /** 0-based order in the event. */
    val position: Int,
)

/**
 * One purchase of an event, either:
 * - mine: [operationId] is my expense, which holds everything else; the row goes with it. [onlyMine] says that nobody
 *   shares it, since then nothing in the expense tells it from one that is not split yet.
 * - someone else's: a draft paid by [payerId], seen by no balance. A split fills [myShareMinor], [myRule] and the
 *   `event_share` rows, and writes my share as the expense [expenseId], unless it is 0. When that expense is deleted
 *   the draft counts as not split again.
 */
@Entity(
    tableName = "event_purchase",
    foreignKeys = [
        ForeignKey(
            entity = EventEntity::class,
            parentColumns = ["id"],
            childColumns = ["event_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = OperationEntity::class,
            parentColumns = ["id"],
            childColumns = ["operation_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = EventPersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["payer_id"],
        ),
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["currency_code"],
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = OperationEntity::class,
            parentColumns = ["id"],
            childColumns = ["expense_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["event_id"]),
        Index(value = ["operation_id"], unique = true),
        Index(value = ["expense_id"], unique = true),
        Index(value = ["payer_id"]),
        Index(value = ["category_id"]),
        Index(value = ["currency_code"]),
    ],
)
data class EventPurchaseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "event_id") val eventId: Long,
    @ColumnInfo(name = "operation_id") val operationId: Long? = null,
    @ColumnInfo(name = "only_mine") val onlyMine: Boolean = false,
    @ColumnInfo(name = "payer_id") val payerId: Long? = null,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long? = null,
    @ColumnInfo(name = "currency_code") val currencyCode: String? = null,
    @ColumnInfo(name = "occurred_at") val occurredAt: Long? = null,
    val note: String? = null,
    @ColumnInfo(name = "category_id") val categoryId: Long? = null,
    @ColumnInfo(name = "my_share_minor") val myShareMinor: Long? = null,
    @ColumnInfo(name = "my_rule") val myRule: String? = null,
    /** The rate [expenseId] was converted at, when the payer's debt has another currency and it was not typed. */
    @ColumnInfo(name = "my_rate") val myRate: String? = null,
    @ColumnInfo(name = "my_rate_date") val myRateDate: String? = null,
    @ColumnInfo(name = "expense_id") val expenseId: Long? = null,
    /**
     * Who shares it once it is split, as text (`SplitDraft.save`): null while nobody chose, empty when it is its payer's
     * alone. Gone after the split, which has the shares then.
     */
    val plan: String? = null,
)

/**
 * In an event, [personId] settles up through [throughId]; null is me in both. Whoever has no row settles with everybody
 * directly. The moves that follow from it are [EventTransferEntity] rows.
 */
@Entity(
    tableName = "event_route",
    foreignKeys = [
        ForeignKey(
            entity = EventEntity::class,
            parentColumns = ["id"],
            childColumns = ["event_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = EventPersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["person_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = EventPersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["through_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["event_id"]),
        Index(value = ["person_id"], unique = true),
        Index(value = ["through_id"]),
    ],
)
data class EventRouteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "event_id") val eventId: Long,
    @ColumnInfo(name = "person_id") val personId: Long?,
    @ColumnInfo(name = "through_id") val throughId: Long?,
)

/** A share of someone else's purchase, the payer's own included; mine is in [EventPurchaseEntity]. */
@Entity(
    tableName = "event_share",
    primaryKeys = ["purchase_id", "person_id"],
    foreignKeys = [
        ForeignKey(
            entity = EventPurchaseEntity::class,
            parentColumns = ["id"],
            childColumns = ["purchase_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = EventPersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["person_id"],
        ),
    ],
    indices = [Index(value = ["person_id"])],
)
data class EventShareEntity(
    @ColumnInfo(name = "purchase_id") val purchaseId: Long,
    @ColumnInfo(name = "person_id") val personId: Long,
    @ColumnInfo(name = "share_minor") val shareMinor: Long,
    val rule: String,
    /** 0-based order in the split. */
    val position: Int,
)

@Entity(
    tableName = "operation_tag",
    primaryKeys = ["operation_id", "tag_id"],
    foreignKeys = [
        ForeignKey(
            entity = OperationEntity::class,
            parentColumns = ["id"],
            childColumns = ["operation_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TagEntity::class,
            parentColumns = ["id"],
            childColumns = ["tag_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["tag_id", "operation_id"])],
)
data class OperationTagEntity(
    @ColumnInfo(name = "operation_id") val operationId: Long,
    @ColumnInfo(name = "tag_id") val tagId: Long,
)

@Entity(tableName = "app_setting")
data class AppSettingEntity(
    @PrimaryKey val key: String,
    val value: String,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/**
 * Latest cached market rate for one directed pair. `rate` is a canonical plain decimal string,
 * never a floating point column. Positivity and `base <> quote` are checked by [InvariantChecker].
 */
@Entity(
    tableName = "exchange_rate",
    primaryKeys = ["base_currency", "quote_currency"],
    foreignKeys = [
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["base_currency"],
        ),
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["quote_currency"],
        ),
    ],
    indices = [Index(value = ["quote_currency"])],
)
data class ExchangeRateEntity(
    @ColumnInfo(name = "base_currency") val baseCurrency: String,
    @ColumnInfo(name = "quote_currency") val quoteCurrency: String,
    val rate: String,
    val source: String,
    @ColumnInfo(name = "quote_date") val quoteDate: String,
    @ColumnInfo(name = "fetched_at") val fetchedAt: Long,
)

@Entity(
    tableName = "recurring_schedule",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
        ),
    ],
    indices = [
        Index(value = ["account_id"]),
        Index(value = ["category_id"]),
        Index(value = ["status", "next_date"]),
    ],
)
data class RecurringScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: TransactionKind,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "category_id") val categoryId: Long?,
    val unit: RecurrenceUnit,
    @ColumnInfo(name = "interval_count") val intervalCount: Int,
    @ColumnInfo(name = "start_date") val startDate: Long,
    @ColumnInfo(name = "end_date") val endDate: Long?,
    @ColumnInfo(name = "next_date") val nextDate: Long?,
    val status: ScheduleStatus,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "recurring_schedule_tag",
    primaryKeys = ["schedule_id", "tag_id"],
    foreignKeys = [
        ForeignKey(
            entity = RecurringScheduleEntity::class,
            parentColumns = ["id"],
            childColumns = ["schedule_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TagEntity::class,
            parentColumns = ["id"],
            childColumns = ["tag_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["tag_id", "schedule_id"])],
)
data class RecurringScheduleTagEntity(
    @ColumnInfo(name = "schedule_id") val scheduleId: Long,
    @ColumnInfo(name = "tag_id") val tagId: Long,
)

@Entity(
    tableName = "recurring_occurrence",
    foreignKeys = [
        ForeignKey(
            entity = RecurringScheduleEntity::class,
            parentColumns = ["id"],
            childColumns = ["schedule_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = OperationEntity::class,
            parentColumns = ["id"],
            childColumns = ["operation_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["schedule_id", "occurrence_date"], unique = true),
        Index(value = ["operation_id"]),
    ],
)
data class RecurringOccurrenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "schedule_id") val scheduleId: Long,
    @ColumnInfo(name = "occurrence_date") val occurrenceDate: Long,
    val status: OccurrenceStatus,
    @ColumnInfo(name = "operation_id") val operationId: Long?,
    @ColumnInfo(name = "handled_at") val handledAt: Long,
)

