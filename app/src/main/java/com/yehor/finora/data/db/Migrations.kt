package com.yehor.finora.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v4 changes `ledger_entry` indexes only (`docs/performance/indexes.md`). Written by hand because
 * Room's auto-migration copies the whole table for an index change; this touches no rows.
 */
val MIGRATION_3_4: Migration = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP INDEX IF EXISTS `index_ledger_entry_operation_id`")
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_ledger_entry_operation_id_account_id_currency_code_amount_minor` " +
                    "ON `ledger_entry` (`operation_id`, `account_id`, `currency_code`, `amount_minor`)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_ledger_entry_occurred_at` ON `ledger_entry` (`occurred_at`)")
    }
}

/**
 * The manual production migration chain. Versions 2 and 3 are `@AutoMigration`s declared on
 * [FinoraDatabase]. `fallbackToDestructiveMigration` must never be used. Every version bump adds a
 * migration plus a `MigrationTestHelper` test.
 */
val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_3_4)
