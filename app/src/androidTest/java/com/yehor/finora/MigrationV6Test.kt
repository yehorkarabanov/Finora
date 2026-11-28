package com.yehor.finora

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.ALL_MIGRATIONS
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.MIGRATION_5_6
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MigrationV6Test {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        FinoraDatabase::class.java
    )

    private data class Row(
        val id: Long,
        val name: String,
        val currency: String,
        val type: String,
        val icon: String?,
        val color: Long?,
        val description: String?,
        val status: String,
        val createdAt: Long,
    )

    /** Deliberately not in id order: positions must follow id, not insert order. */
    private val rows = listOf(
        Row(3, "Savings", "EUR", "SAVINGS", "piggy", 0xFF00FF00, "Rainy day", "ACTIVE", 300),
        Row(1, "Cash", "USD", "CASH", null, null, null, "ACTIVE", 100),
        Row(2, "Old card", "USD", "CARD", "card", 0xFF112233, "Closed", "ARCHIVED", 200),
    )

    private fun SupportSQLiteDatabase.seed(accounts: List<Row>) {
        // MigrationTestHelper does not run the database callback, so currencies are not seeded.
        execSQL("INSERT INTO currency (code, scale, symbol, name) VALUES ('USD', 2, '$', 'US Dollar')")
        execSQL("INSERT INTO currency (code, scale, symbol, name) VALUES ('EUR', 2, 'E', 'Euro')")
        accounts.forEach { r ->
            execSQL(
                "INSERT INTO account (id, name, currency_code, type, icon, color, description, status, created_at) " +
                        "VALUES (${r.id}, '${r.name}', '${r.currency}', '${r.type}', ${r.icon.sql()}, " +
                        "${r.color ?: "NULL"}, ${r.description.sql()}, '${r.status}', ${r.createdAt})"
            )
        }
    }

    private fun String?.sql() = if (this == null) "NULL" else "'$this'"

    private fun migrate(name: String, accounts: List<Row>): SupportSQLiteDatabase {
        helper.createDatabase(name, 5).apply {
            seed(accounts)
            close()
        }
        return helper.runMigrationsAndValidate(name, 6, true, MIGRATION_5_6)
    }

    private fun positions(db: SupportSQLiteDatabase): Map<Long, Int> =
        db.query("SELECT id, position FROM account ORDER BY id").use {
            buildMap { while (it.moveToNext()) put(it.getLong(0), it.getInt(1)) }
        }

    @Test
    fun positionsFollowId() {
        val db = migrate("migration-5-6-positions", rows)
        assertEquals(mapOf(1L to 0, 2L to 1, 3L to 2), positions(db))
        db.close()
    }

    @Test
    fun otherColumnsUnchanged() {
        val db = migrate("migration-5-6-columns", rows)
        val actual = db.query(
            "SELECT id, name, currency_code, type, icon, color, description, status, created_at " +
                    "FROM account ORDER BY id"
        ).use {
            buildList {
                while (it.moveToNext()) {
                    add(
                        Row(
                            id = it.getLong(0),
                            name = it.getString(1),
                            currency = it.getString(2),
                            type = it.getString(3),
                            icon = if (it.isNull(4)) null else it.getString(4),
                            color = if (it.isNull(5)) null else it.getLong(5),
                            description = if (it.isNull(6)) null else it.getString(6),
                            status = it.getString(7),
                            createdAt = it.getLong(8),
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
        val db = migrate("migration-5-6-empty", emptyList())
        val count = db.query("SELECT COUNT(*) FROM account").use { it.moveToFirst(); it.getInt(0) }
        assertEquals(0, count)
        db.close()
    }

    @Test
    fun fullChainFromV1KeepsIdOrder() {
        helper.createDatabase("migration-1-6-chain", 1).apply {
            execSQL("INSERT INTO currency (code, scale, symbol, name) VALUES ('USD', 2, '$', 'US Dollar')")
            execSQL(
                "INSERT INTO account (id, name, currency_code, type, icon, color, description, status, created_at) " +
                        "VALUES (2, 'Second', 'USD', 'CASH', NULL, NULL, NULL, 'ACTIVE', 200)"
            )
            execSQL(
                "INSERT INTO account (id, name, currency_code, type, icon, color, description, status, created_at) " +
                        "VALUES (1, 'First', 'USD', 'CASH', NULL, NULL, NULL, 'ACTIVE', 100)"
            )
            close()
        }
        val db = helper.runMigrationsAndValidate("migration-1-6-chain", 6, true, *ALL_MIGRATIONS)
        assertEquals(mapOf(1L to 0, 2L to 1), positions(db))
        db.close()
    }

    @Test
    fun idGapsStillGiveDensePositions() {
        val gap = listOf(
            Row(5, "Far", "USD", "CASH", null, null, null, "ACTIVE", 500),
            Row(1, "Near", "USD", "CASH", null, null, null, "ACTIVE", 100),
        )
        val db = migrate("migration-5-6-gap", gap)
        assertEquals(mapOf(1L to 0, 5L to 1), positions(db))
        db.close()
    }
}
