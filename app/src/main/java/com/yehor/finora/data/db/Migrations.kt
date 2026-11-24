package com.yehor.finora.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.yehor.finora.domain.category.DefaultCategories

/**
 * v4 changes `ledger_entry` indexes only (index audit, 2026-11-21). Written by hand because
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
 * v5 adds `category.seed_key` and backfills it from the default catalogue. A key goes to the
 * lowest-id row that is still unkeyed and matches the seed entry by name and type (children also
 * by parent name, with a top-level parent of the same type). Renamed or user rows stay NULL, and
 * `name` is never rewritten.
 */
val MIGRATION_4_5: Migration = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `category` ADD COLUMN `seed_key` TEXT")
        DefaultCategories.all.forEach { (type, parent) ->
            db.execSQL(
                "UPDATE category SET seed_key = ? WHERE id = (" +
                        "SELECT MIN(id) FROM category WHERE seed_key IS NULL AND name = ? AND type = ? AND parent_id IS NULL)",
                arrayOf<Any>(parent.key, parent.name, type.name),
            )
            parent.children.forEach { child ->
                db.execSQL(
                    "UPDATE category SET seed_key = ? WHERE id = (" +
                            "SELECT MIN(c.id) FROM category c JOIN category p ON c.parent_id = p.id " +
                            "WHERE c.seed_key IS NULL AND c.name = ? AND c.type = ? AND p.name = ? " +
                            "AND p.type = c.type AND p.parent_id IS NULL)",
                    arrayOf<Any>(child.key, child.name, type.name, parent.name),
                )
            }
        }
    }
}

/**
 * The manual production migration chain. Versions 2 and 3 are `@AutoMigration`s declared on
 * [FinoraDatabase]. `fallbackToDestructiveMigration` must never be used. Every version bump adds a
 * migration plus a `MigrationTestHelper` test.
 */
val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_3_4, MIGRATION_4_5)
