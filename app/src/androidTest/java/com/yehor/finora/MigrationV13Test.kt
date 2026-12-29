package com.yehor.finora

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.ALL_MIGRATIONS
import com.yehor.finora.data.db.FinoraDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Version 13 adds who of an event settles up through whom. */
class MigrationV13Test {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), FinoraDatabase::class.java)

    private fun SupportSQLiteDatabase.rows(sql: String): List<List<String?>> = query(sql).use { c ->
        buildList { while (c.moveToNext()) add(List(c.columnCount) { c.getString(it) }) }
    }

    @Test
    fun eventsStayAndEverybodySettlesDirectly() {
        val name = "migration-12-13"
        val event = "SELECT id, name, code, created_at, fewest_transfers FROM event"
        val people = "SELECT id, event_id, name, color, position FROM event_person"
        val before = helper.createDatabase(name, 12).run {
            execSQL("INSERT INTO event (id, name, code, created_at, fewest_transfers) VALUES (1, 'New Year', 'k7m2', 1, 1)")
            execSQL("INSERT INTO event_person (id, event_id, name, color, position) VALUES (1, 1, 'Vadym', 0, 0), (2, 1, 'Anna', 0, 1)")
            (rows(event) + rows(people)).also { close() }
        }
        val db = helper.runMigrationsAndValidate(name, 13, true)
        assertEquals(before, db.rows(event) + db.rows(people))
        assertEquals(emptyList<Any>(), db.rows("SELECT * FROM event_route"))
        db.close()
    }

    @Test
    fun fullChainFromV1() {
        helper.createDatabase("migration-1-13", 1).close()
        helper.runMigrationsAndValidate("migration-1-13", 13, true, *ALL_MIGRATIONS).close()
    }
}
