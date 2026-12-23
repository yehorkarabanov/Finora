package com.yehor.finora

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.ALL_MIGRATIONS
import com.yehor.finora.data.db.FinoraDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Version 8 adds the two tables of shared expenses and changes nothing else. */
class MigrationV8Test {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), FinoraDatabase::class.java)

    private val tables = listOf("account", "category", "operation", "ledger_entry", "tag", "operation_tag")

    private fun SupportSQLiteDatabase.dump(): Map<String, List<List<String?>>> = tables.associateWith { table ->
        query("SELECT * FROM $table ORDER BY 1, 2").use { c ->
            buildList { while (c.moveToNext()) add(List(c.columnCount) { c.getString(it) }) }
        }
    }

    private fun SupportSQLiteDatabase.count(table: String) = query("SELECT COUNT(*) FROM $table").use { it.moveToFirst(); it.getInt(0) }

    @Test
    fun rowsAreKeptAndNothingIsShared() {
        val name = "migration-7-8"
        val before = helper.createDatabase(name, 7).run {
            execSQL("INSERT INTO currency (code, scale, symbol, name) VALUES ('PLN', 2, 'zl', 'Zloty')")
            execSQL("INSERT INTO account (id, name, currency_code, type, status, created_at, position) VALUES (1, 'Main', 'PLN', 'BANK', 'ACTIVE', 1, 0), (2, 'Denys', 'PLN', 'DEBT', 'ACTIVE', 2, 1)")
            execSQL("INSERT INTO category (id, name, type, created_at, position) VALUES (1, 'Food', 'EXPENSE', 1, 0)")
            execSQL("INSERT INTO operation (id, type, occurred_at, category_id, description, created_at, updated_at) VALUES (1, 'EXPENSE', 10, 1, 'Lunch', 10, 10), (2, 'TRANSFER', 20, NULL, NULL, 20, 20)")
            execSQL("INSERT INTO ledger_entry (id, operation_id, account_id, currency_code, amount_minor, occurred_at) VALUES (1, 1, 1, 'PLN', -100, 10), (2, 2, 1, 'PLN', -50, 20), (3, 2, 2, 'PLN', 50, 20)")
            execSQL("INSERT INTO tag (id, name, created_at) VALUES (1, 'trip', 1)")
            execSQL("INSERT INTO operation_tag (operation_id, tag_id) VALUES (1, 1)")
            dump().also { close() }
        }
        val db = helper.runMigrationsAndValidate(name, 8, true)
        assertEquals(before, db.dump())
        assertEquals(0, db.count("expense_split"))
        assertEquals(0, db.count("expense_share"))
        db.close()
    }

    @Test
    fun fullChainFromV1() {
        helper.createDatabase("migration-1-8", 1).close()
        helper.runMigrationsAndValidate("migration-1-8", 8, true, *ALL_MIGRATIONS).close()
    }
}
