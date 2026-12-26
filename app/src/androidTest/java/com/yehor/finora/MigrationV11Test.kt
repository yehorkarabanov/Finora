package com.yehor.finora

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.ALL_MIGRATIONS
import com.yehor.finora.data.db.FinoraDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Version 11 adds the four tables of events and changes nothing else. */
class MigrationV11Test {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), FinoraDatabase::class.java)

    private val tables = listOf("account", "category", "operation", "ledger_entry", "expense_split", "expense_share")

    private fun SupportSQLiteDatabase.dump(): Map<String, List<List<String?>>> = tables.associateWith { table ->
        query("SELECT * FROM $table ORDER BY 1, 2").use { c ->
            buildList { while (c.moveToNext()) add(List(c.columnCount) { c.getString(it) }) }
        }
    }

    private fun SupportSQLiteDatabase.count(table: String) = query("SELECT COUNT(*) FROM $table").use { it.moveToFirst(); it.getInt(0) }

    @Test
    fun rowsAreKeptAndThereAreNoEvents() {
        val name = "migration-10-11"
        val before = helper.createDatabase(name, 10).run {
            execSQL("INSERT INTO currency (code, scale, symbol, name) VALUES ('PLN', 2, 'zl', 'Zloty')")
            execSQL("INSERT INTO account (id, name, currency_code, type, status, created_at, position) VALUES (1, 'Main', 'PLN', 'BANK', 'ACTIVE', 1, 0), (2, 'Denys', 'PLN', 'DEBT', 'ACTIVE', 2, 1)")
            execSQL("INSERT INTO category (id, name, type, created_at, position) VALUES (1, 'Food', 'EXPENSE', 1, 0)")
            execSQL("INSERT INTO operation (id, type, occurred_at, category_id, description, created_at, updated_at) VALUES (1, 'EXPENSE', 10, 1, 'Lunch', 10, 10)")
            execSQL("INSERT INTO ledger_entry (id, operation_id, account_id, currency_code, amount_minor, occurred_at) VALUES (1, 1, 1, 'PLN', -100, 10), (2, 1, 2, 'PLN', 50, 10)")
            execSQL("INSERT INTO expense_split (operation_id, my_share_minor, my_rule) VALUES (1, 50, 'EQUAL')")
            execSQL("INSERT INTO expense_share (operation_id, account_id, share_minor, rule, position) VALUES (1, 2, 50, 'EQUAL', 0)")
            dump().also { close() }
        }
        val db = helper.runMigrationsAndValidate(name, 11, true)
        assertEquals(before, db.dump())
        listOf("event", "event_person", "event_purchase", "event_share").forEach { assertEquals(it, 0, db.count(it)) }
        db.close()
    }

    @Test
    fun fullChainFromV1() {
        helper.createDatabase("migration-1-11", 1).close()
        helper.runMigrationsAndValidate("migration-1-11", 11, true, *ALL_MIGRATIONS).close()
    }
}
