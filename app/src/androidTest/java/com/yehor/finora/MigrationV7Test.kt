package com.yehor.finora

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.ALL_MIGRATIONS
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.MIGRATION_6_7
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MigrationV7Test {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        FinoraDatabase::class.java
    )

    private data class Row(
        val id: Long,
        val name: String,
        val icon: String?,
        val color: Long?,
        val type: String,
        val parentId: Long?,
        val createdAt: Long,
        val seedKey: String?,
    )

    /** Deliberately not in id order: positions must follow id within each (type, parent) group. */
    private val rows = listOf(
        Row(5, "Rent", "home", 0xFF112233, "EXPENSE", null, 500, "rent"),
        Row(2, "Food", "restaurant", null, "EXPENSE", null, 200, null),
        Row(9, "Fun", null, null, "EXPENSE", null, 900, null),
        Row(7, "Cafe", "coffee", 0xFF445566, "EXPENSE", 2, 700, "cafe"),
        Row(3, "Groceries", null, null, "EXPENSE", 2, 300, null),
        Row(4, "Salary", "cash", 0xFF00FF00, "INCOME", null, 400, "salary"),
    )

    private fun String?.sql() = if (this == null) "NULL" else "'$this'"

    private fun SupportSQLiteDatabase.insertCategory(r: Row) {
        execSQL(
            "INSERT INTO category (id, name, icon, color, type, parent_id, created_at, seed_key) " +
                    "VALUES (${r.id}, '${r.name}', ${r.icon.sql()}, ${r.color ?: "NULL"}, '${r.type}', " +
                    "${r.parentId ?: "NULL"}, ${r.createdAt}, ${r.seedKey.sql()})"
        )
    }

    private fun migrate(name: String, categories: List<Row>): SupportSQLiteDatabase {
        helper.createDatabase(name, 6).apply {
            categories.forEach { insertCategory(it) }
            close()
        }
        return helper.runMigrationsAndValidate(name, 7, true, MIGRATION_6_7)
    }

    private fun positions(db: SupportSQLiteDatabase): Map<Long, Int> =
        db.query("SELECT id, position FROM category ORDER BY id").use {
            buildMap { while (it.moveToNext()) put(it.getLong(0), it.getInt(1)) }
        }

    @Test
    fun positionsFollowIdPerGroup() {
        val db = migrate("migration-6-7-positions", rows)
        assertEquals(mapOf(2L to 0, 5L to 1, 9L to 2, 3L to 0, 7L to 1, 4L to 0), positions(db))
        db.close()
    }

    @Test
    fun otherColumnsUnchanged() {
        val db = migrate("migration-6-7-columns", rows)
        val actual = db.query(
            "SELECT id, name, icon, color, type, parent_id, created_at, seed_key FROM category ORDER BY id"
        ).use {
            buildList {
                while (it.moveToNext()) {
                    add(
                        Row(
                            id = it.getLong(0),
                            name = it.getString(1),
                            icon = if (it.isNull(2)) null else it.getString(2),
                            color = if (it.isNull(3)) null else it.getLong(3),
                            type = it.getString(4),
                            parentId = if (it.isNull(5)) null else it.getLong(5),
                            createdAt = it.getLong(6),
                            seedKey = if (it.isNull(7)) null else it.getString(7),
                        )
                    )
                }
            }
        }
        assertEquals(rows.sortedBy { it.id }, actual)
        db.close()
    }

    @Test
    fun emptyTableMigrates() {
        // createDatabase does not run the seed callback, so the table starts empty.
        val db = migrate("migration-6-7-empty", emptyList())
        val count = db.query("SELECT COUNT(*) FROM category").use { it.moveToFirst(); it.getInt(0) }
        assertEquals(0, count)
        db.close()
    }

    @Test
    fun fullChainFromV1KeepsIdOrder() {
        helper.createDatabase("migration-1-7-chain", 1).apply {
            execSQL(
                "INSERT INTO category (id, name, icon, color, type, parent_id, created_at) " +
                        "VALUES (2, 'Second', NULL, NULL, 'EXPENSE', NULL, 200)"
            )
            execSQL(
                "INSERT INTO category (id, name, icon, color, type, parent_id, created_at) " +
                        "VALUES (1, 'First', NULL, NULL, 'EXPENSE', NULL, 100)"
            )
            execSQL(
                "INSERT INTO category (id, name, icon, color, type, parent_id, created_at) " +
                        "VALUES (3, 'Child', NULL, NULL, 'EXPENSE', 1, 300)"
            )
            close()
        }
        val db = helper.runMigrationsAndValidate("migration-1-7-chain", 7, true, *ALL_MIGRATIONS)
        assertEquals(mapOf(1L to 0, 2L to 1, 3L to 0), positions(db))
        db.close()
    }
}
