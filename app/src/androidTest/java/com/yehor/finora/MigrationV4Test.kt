package com.yehor.finora

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.ALL_MIGRATIONS
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.MIGRATION_3_4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MigrationV4Test {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        FinoraDatabase::class.java
    )

    @Test
    fun migration3To4KeepsLedgerRowsAndSwapsIndexes() {
        val name = "migration-3-4"
        helper.createDatabase(name, 3).apply {
            execSQL("INSERT INTO currency (code, scale, symbol, name) VALUES ('USD', 2, '$', 'Dollar')")
            execSQL("INSERT INTO account (id, name, currency_code, type, icon, color, description, status, created_at) VALUES (1, 'Checking', 'USD', 'CHECKING', NULL, NULL, NULL, 'ACTIVE', 100)")
            execSQL("INSERT INTO operation (id, type, occurred_at, category_id, description, opening_account_id, created_at, updated_at) VALUES (1, 'EXPENSE', 100, NULL, 'Lunch', NULL, 100, 100)")
            execSQL("INSERT INTO ledger_entry (id, operation_id, account_id, currency_code, amount_minor, occurred_at) VALUES (7, 1, 1, 'USD', -1500, 100)")
            close()
        }

        val db = helper.runMigrationsAndValidate(name, 4, true, MIGRATION_3_4)

        db.query("SELECT id, operation_id, account_id, currency_code, amount_minor, occurred_at FROM ledger_entry")
            .use {
                assertTrue(it.moveToFirst())
                assertEquals(7L, it.getLong(0))
                assertEquals(1L, it.getLong(1))
                assertEquals(1L, it.getLong(2))
                assertEquals("USD", it.getString(3))
                assertEquals(-1500L, it.getLong(4))
                assertEquals(100L, it.getLong(5))
            }
        val indexes =
            db.query("SELECT name FROM sqlite_master WHERE type = 'index' AND tbl_name = 'ledger_entry' AND name LIKE 'index_%' ORDER BY name")
                .use {
                    buildList { while (it.moveToNext()) add(it.getString(0)) }
                }
        assertEquals(
            listOf(
                "index_ledger_entry_account_id_occurred_at_amount_minor",
                "index_ledger_entry_occurred_at",
                "index_ledger_entry_operation_id_account_id_currency_code_amount_minor",
            ),
            indexes,
        )
        db.close()
    }

    /** The join from `operation` into `ledger_entry` must not read the table row any more. */
    @Test
    fun operationJoinUsesTheCoveringIndex() {
        val name = "migration-3-4-plan"
        helper.createDatabase(name, 3).close()
        val db = helper.runMigrationsAndValidate(name, 4, true, *ALL_MIGRATIONS)
        val plan = db.query(
            "EXPLAIN QUERY PLAN SELECT e.account_id, e.currency_code, SUM(e.amount_minor) FROM operation o " +
                    "JOIN ledger_entry e ON e.operation_id = o.id WHERE o.type = 'EXPENSE' GROUP BY 1, 2",
        )
            .use { c -> buildList { while (c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("detail"))) } }
        assertTrue(
            plan.toString(),
            plan.any { it.contains("COVERING INDEX index_ledger_entry_operation_id_account_id_currency_code_amount_minor") })
        db.close()
    }
}
