package com.yehor.finora

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.ALL_MIGRATIONS
import com.yehor.finora.data.db.FinoraDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Version 12 adds the plan of a purchase, the switch for fewer transfers and the transfers of an event. */
class MigrationV12Test {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), FinoraDatabase::class.java)

    private fun SupportSQLiteDatabase.rows(sql: String): List<List<String?>> = query(sql).use { c ->
        buildList { while (c.moveToNext()) add(List(c.columnCount) { c.getString(it) }) }
    }

    @Test
    fun eventsStayAndNothingIsPlannedOrMoved() {
        val name = "migration-11-12"
        val event = "SELECT id, name, code, created_at FROM event"
        val purchase = "SELECT id, event_id, payer_id, amount_minor, currency_code, note FROM event_purchase"
        val before = helper.createDatabase(name, 11).run {
            execSQL("INSERT INTO currency (code, scale, symbol, name) VALUES ('PLN', 2, 'zl', 'Zloty')")
            execSQL("INSERT INTO event (id, name, code, created_at) VALUES (1, 'New Year', 'k7m2', 1)")
            execSQL("INSERT INTO event_person (id, event_id, name, color, position) VALUES (1, 1, 'Vadym', 0, 0)")
            execSQL("INSERT INTO event_purchase (id, event_id, only_mine, payer_id, amount_minor, currency_code, occurred_at, note) VALUES (1, 1, 0, 1, 12000, 'PLN', 10, 'Pizza')")
            (rows(event) + rows(purchase)).also { close() }
        }
        val db = helper.runMigrationsAndValidate(name, 12, true)
        assertEquals(before, db.rows(event) + db.rows(purchase))
        assertEquals(listOf(listOf<String?>("0")), db.rows("SELECT fewest_transfers FROM event"))
        assertEquals(listOf(listOf<String?>(null)), db.rows("SELECT plan FROM event_purchase"))
        assertEquals(emptyList<Any>(), db.rows("SELECT * FROM event_transfer"))
        db.close()
    }

    @Test
    fun fullChainFromV1() {
        helper.createDatabase("migration-1-12", 1).close()
        helper.runMigrationsAndValidate("migration-1-12", 12, true, *ALL_MIGRATIONS).close()
    }
}
