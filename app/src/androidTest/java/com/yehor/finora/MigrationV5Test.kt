package com.yehor.finora

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.ALL_MIGRATIONS
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.MIGRATION_4_5
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MigrationV5Test {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        FinoraDatabase::class.java
    )

    /** id, name, type, parent id (null for top level). */
    private data class Row(val id: Long, val name: String, val type: String, val parentId: Long? = null)

    private fun migrate(name: String, rows: List<Row>): SupportSQLiteDatabase {
        helper.createDatabase(name, 4).apply {
            // Parents first so foreign keys hold.
            rows.sortedBy { it.parentId != null }.forEach { r ->
                execSQL(
                    "INSERT INTO category (id, name, icon, color, type, parent_id, created_at) " +
                            "VALUES (${r.id}, '${r.name.replace("'", "''")}', NULL, NULL, '${r.type}', ${r.parentId ?: "NULL"}, 100)"
                )
            }
            close()
        }
        return helper.runMigrationsAndValidate(name, 5, true, MIGRATION_4_5)
    }

    private fun keys(db: SupportSQLiteDatabase): Map<Long, String?> =
        db.query("SELECT id, seed_key FROM category ORDER BY id").use {
            buildMap { while (it.moveToNext()) put(it.getLong(0), if (it.isNull(1)) null else it.getString(1)) }
        }

    @Test
    fun fullChainFromV1() {
        helper.createDatabase("migration-1-5-chain", 1).apply {
            execSQL(
                "INSERT INTO category (id, name, icon, color, type, parent_id, created_at) " +
                        "VALUES (1, 'Food', NULL, NULL, 'EXPENSE', NULL, 100)"
            )
            execSQL(
                "INSERT INTO category (id, name, icon, color, type, parent_id, created_at) " +
                        "VALUES (2, 'Groceries', NULL, NULL, 'EXPENSE', 1, 100)"
            )
            close()
        }
        val db = helper.runMigrationsAndValidate("migration-1-5-chain", 5, true, *ALL_MIGRATIONS)
        assertEquals(mapOf<Long, String?>(1L to "food", 2L to "groceries"), keys(db))
        db.close()
    }

    @Test
    fun seededRowsGetKeys() {
        val db = migrate(
            "migration-4-5-seeded",
            listOf(
                Row(1, "Food", "EXPENSE"),
                Row(2, "Groceries", "EXPENSE", 1),
                Row(3, "Gifts & Donations", "EXPENSE"),
                Row(4, "Gifts", "EXPENSE", 3),
                Row(5, "Gifts", "INCOME"),
                Row(6, "Other", "EXPENSE"),
                Row(7, "Other", "INCOME"),
                Row(8, "Other", "TRANSFER"),
            ),
        )
        assertEquals(
            mapOf<Long, String?>(
                1L to "food", 2L to "groceries", 3L to "gifts_donations", 4L to "gifts",
                5L to "income_gifts", 6L to "other", 7L to "income_other", 8L to "transfer_other",
            ),
            keys(db),
        )
        db.close()
    }

    @Test
    fun renamedAndUserRowsStayNull() {
        val db = migrate(
            "migration-4-5-renamed",
            listOf(
                Row(1, "Meals", "EXPENSE"),
                Row(2, "Groceries", "EXPENSE", 1),
                Row(3, "Taxi", "EXPENSE"),
                Row(4, "Food", "INCOME"),
            ),
        )
        assertEquals(mapOf<Long, String?>(1L to null, 2L to null, 3L to null, 4L to null), keys(db))
        db.close()
    }

    @Test
    fun duplicatesGetOneKey() {
        val db = migrate(
            "migration-4-5-duplicates",
            listOf(Row(1, "Food", "EXPENSE"), Row(2, "Food", "EXPENSE")),
        )
        assertEquals(mapOf<Long, String?>(1L to "food", 2L to null), keys(db))
        db.close()
    }

    @Test
    fun namesAreUntouched() {
        val rows = listOf(
            Row(1, "Food", "EXPENSE"),
            Row(2, "Groceries", "EXPENSE", 1),
            Row(3, "Meals", "EXPENSE"),
            Row(4, "Other", "TRANSFER"),
        )
        val db = migrate("migration-4-5-names", rows)
        val names = db.query("SELECT id, name FROM category ORDER BY id").use {
            buildMap { while (it.moveToNext()) put(it.getLong(0), it.getString(1)) }
        }
        assertEquals(rows.associate { it.id to it.name }, names)
        db.close()
    }
}
