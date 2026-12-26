package com.yehor.finora

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.ALL_MIGRATIONS
import com.yehor.finora.data.db.FinoraDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Version 10 adds the bill's share to `expense_share`, null in every row, and changes nothing else. */
class MigrationV10Test {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), FinoraDatabase::class.java)

    private val tables = listOf("account", "category", "operation", "ledger_entry", "tag", "operation_tag", "expense_split", "payment_part")

    private fun SupportSQLiteDatabase.dump(): Map<String, List<List<String?>>> = tables.associateWith { table ->
        query("SELECT * FROM $table ORDER BY 1, 2").use { c ->
            buildList { while (c.moveToNext()) add(List(c.columnCount) { c.getString(it) }) }
        }
    }

    @Test
    fun addsAnEmptyColumnAndKeepsEverything() {
        val name = "migration-9-10"
        val before = helper.createDatabase(name, 9).run {
            execSQL("INSERT INTO currency (code, scale, symbol, name) VALUES ('PLN', 2, 'zl', 'Zloty')")
            execSQL("INSERT INTO account (id, name, currency_code, type, status, created_at, position) VALUES (1, 'Main', 'PLN', 'BANK', 'ACTIVE', 1, 0), (2, 'Denys', 'PLN', 'DEBT', 'ACTIVE', 2, 1)")
            execSQL("INSERT INTO category (id, name, type, created_at, position) VALUES (1, 'Food', 'EXPENSE', 1, 0)")
            execSQL("INSERT INTO operation (id, type, occurred_at, category_id, description, created_at, updated_at) VALUES (1, 'EXPENSE', 10, 1, 'Lunch', 10, 10), (2, 'TRANSFER', 20, NULL, NULL, 20, 20)")
            execSQL("INSERT INTO ledger_entry (id, operation_id, account_id, currency_code, amount_minor, occurred_at) VALUES (1, 1, 1, 'PLN', -100, 10), (2, 2, 1, 'PLN', -50, 20), (3, 2, 2, 'PLN', 50, 20)")
            execSQL("INSERT INTO tag (id, name, created_at) VALUES (1, 'trip', 1)")
            execSQL("INSERT INTO operation_tag (operation_id, tag_id) VALUES (1, 1)")
            execSQL("INSERT INTO ledger_entry (id, operation_id, account_id, currency_code, amount_minor, occurred_at) VALUES (4, 1, 2, 'PLN', 40, 10)")
            execSQL("INSERT INTO expense_split (operation_id, my_share_minor, my_rule) VALUES (1, 60, 'EQUAL')")
            execSQL("INSERT INTO expense_share (operation_id, account_id, share_minor, rule, position) VALUES (1, 2, 40, 'EXACT', 0)")
            execSQL("INSERT INTO payment_part (operation_id, payment_id, share_minor, rule, position) VALUES (1, 1, 100, 'EQUAL', 0)")
            dump().also { close() }
        }
        val db = helper.runMigrationsAndValidate(name, 10, true)
        assertEquals(before, db.dump())
        db.query("SELECT operation_id, account_id, share_minor, rule, rate, rate_date, position, bill_share_minor FROM expense_share").use { c ->
            assertEquals(1, c.count)
            c.moveToFirst()
            assertEquals(listOf("1", "2", "40", "EXACT", null, null, "0", null), List(c.columnCount) { c.getString(it) })
        }
        db.close()
    }

    @Test
    fun fullChainFromV1() {
        helper.createDatabase("migration-1-10", 1).close()
        helper.runMigrationsAndValidate("migration-1-10", 10, true, *ALL_MIGRATIONS).close()
    }
}
