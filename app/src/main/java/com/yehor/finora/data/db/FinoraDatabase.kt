package com.yehor.finora.data.db

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.yehor.finora.domain.money.CurrencyRegistry

@Database(
    entities = [
        CurrencyEntity::class,
        AccountEntity::class,
        CategoryEntity::class,
        TagEntity::class,
        OperationEntity::class,
        LedgerEntryEntity::class,
        ExpenseSplitEntity::class,
        ExpenseShareEntity::class,
        PaymentPartEntity::class,
        EventEntity::class,
        EventPersonEntity::class,
        EventPurchaseEntity::class,
        EventShareEntity::class,
        EventTransferEntity::class,
        EventRouteEntity::class,
        OperationTagEntity::class,
        AppSettingEntity::class,
        ExchangeRateEntity::class,
        RecurringScheduleEntity::class,
        RecurringScheduleTagEntity::class,
        RecurringOccurrenceEntity::class,
    ],
    version = FinoraDatabase.VERSION,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        // 3 -> 4 is the manual MIGRATION_3_4 in Migrations.kt: an auto-migration would rebuild ledger_entry.
        // 4 -> 5 is the manual MIGRATION_4_5 in Migrations.kt: it adds category.seed_key and backfills it.
        // 5 -> 6 is the manual MIGRATION_5_6 in Migrations.kt: it adds account.position and backfills it by id.
        // 6 -> 7 is the manual MIGRATION_6_7 in Migrations.kt: it adds category.position and backfills it by id per sibling group.
        // Adds expense_split and expense_share, both empty.
        AutoMigration(from = 7, to = 8),
        // Adds payment_part, empty.
        AutoMigration(from = 8, to = 9),
        // Adds expense_share.bill_share_minor, null everywhere: no debt was written on a part in another currency before.
        AutoMigration(from = 9, to = 10),
        // Adds event, event_person, event_purchase and event_share, all empty.
        AutoMigration(from = 10, to = 11),
        // Adds event.fewest_transfers (off), event_purchase.plan (null) and event_transfer (empty).
        AutoMigration(from = 11, to = 12),
        // Adds event_route, empty.
        AutoMigration(from = 12, to = 13),
    ],
)
abstract class FinoraDatabase : RoomDatabase() {
    abstract fun currencyDao(): CurrencyDao
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun tagDao(): TagDao
    abstract fun operationDao(): OperationDao
    abstract fun ledgerEntryDao(): LedgerEntryDao
    abstract fun splitDao(): SplitDao
    abstract fun paymentDao(): PaymentDao
    abstract fun eventDao(): EventDao
    abstract fun operationTagDao(): OperationTagDao
    abstract fun appSettingDao(): AppSettingDao
    abstract fun rateDao(): RateDao
    abstract fun recurringDao(): RecurringDao

    companion object {
        const val VERSION = 13
        const val FILE_NAME = "finora.db"
    }
}

/**
 * Seeds the `currency` table from [CurrencyRegistry] on creation and keeps `foreign_keys=ON`
 * on every open. Currencies added later arrive through migrations.
 */
object FinoraDatabaseCallback : RoomDatabase.Callback() {

    override fun onCreate(db: SupportSQLiteDatabase) {
        CurrencyRegistry.all.forEach { c ->
            db.execSQL(
                "INSERT INTO currency (code, scale, symbol, name) VALUES (?, ?, ?, ?)",
                arrayOf<Any>(c.code, c.scale, c.symbol, c.name),
            )
        }
    }

    override fun onOpen(db: SupportSQLiteDatabase) {
        db.execSQL("PRAGMA foreign_keys = ON")
    }
}
