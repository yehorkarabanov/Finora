package com.yehor.finora

import android.net.Uri
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.SplitFixture.Companion.pln
import com.yehor.finora.data.dataio.BackupExporter
import com.yehor.finora.data.dataio.BackupImporter
import com.yehor.finora.data.dataio.CsvExporter
import com.yehor.finora.data.dataio.PendingImportApplier
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.InvariantChecker
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.domain.dataio.ImportFailure
import com.yehor.finora.domain.dataio.StagingResult
import com.yehor.finora.domain.event.EventPersonDraft
import com.yehor.finora.domain.event.EventSplitPlanner
import com.yehor.finora.domain.event.TheirPurchaseDraft
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.rate.RateTable
import java.io.File
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Events in the CSV file, in a backup, and in the check of a restored one. */
class EventExportTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val fixture = SplitFixture()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val file = File(context.cacheDir, "event-export-test").apply { createNewFile() }

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), FinoraDatabase::class.java)

    @Before
    fun setUp() = runBlocking {
        fixture.december()
        val events = EventRepository(fixture.db, fixture.operations, fixture.accounts, fixture.categories, scope)
        with(fixture) {
            val id = events.create("New Year, 2027", listOf(EventPersonDraft(null, "Denys", 0, denys)))
            val vadym = EventPersonDraft(null, "Vadym", 0, null)
            events.setEvent(coffee, id)
            val pizza = events.savePurchase(id, null, TheirPurchaseDraft(vadym, pln(12_000), day(5), "Pizza", restaurants))
            events.savePurchase(id, null, TheirPurchaseDraft(events.get(id)!!.people.last().let { EventPersonDraft(it.id, it.name, 0, null) }, pln(500), day(6), "Draft", null))
            val event = events.get(id)!!
            val plan = EventSplitPlanner(event.people, RateTable.EMPTY).plan(event.purchases.filter { it.id == pizza })
            events.split(id, plan.writes(), plan.newDebts)
        }
    }

    @After
    fun tearDown() {
        scope.cancelAndJoinBlocking()
        fixture.close()
        file.delete()
        val databases = context.getDatabasePath(FinoraDatabase.FILE_NAME).parentFile
        listOf("", "-wal", "-shm").forEach { File(databases, PendingImportApplier.STAGING_DB_NAME + it).delete() }
    }

    @Test
    fun csvHasTheEventAsTheLastColumnAndNoDrafts() = runBlocking {
        CsvExporter(context, fixture.db, fixture.categories).export(TransactionFilter(), Uri.fromFile(file), "f.csv", ZoneOffset.UTC)
        val lines = file.readText().removePrefix("\uFEFF").trim().lines().map { it.trim() }
        assertTrue(lines.first().endsWith(",split_of,payment,event"))
        val inEvent = lines.filter { it.endsWith(",\"New Year, 2027\"") }
        assertEquals(listOf("Coffee", "Pizza"), inEvent.map { line -> listOf("Coffee", "Pizza").first { it in line } })
        // My share of the pizza, 120 for three; the unsplit draft is nowhere.
        assertTrue(inEvent.last().contains(",-40.00,PLN,"))
        assertTrue(lines.none { "Draft" in it })
    }

    private fun rowsOf(table: String, database: File): List<List<String?>> =
        android.database.sqlite.SQLiteDatabase.openDatabase(database.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT * FROM $table ORDER BY 1, 2", null).use { c ->
                buildList { while (c.moveToNext()) add(List(c.columnCount) { c.getString(it) }) }
            }
        }

    private val staged get() = File(context.getDatabasePath(FinoraDatabase.FILE_NAME).parentFile, PendingImportApplier.STAGING_DB_NAME)

    @Test
    fun backupKeepsEventsAndDrafts() = runBlocking {
        BackupExporter(context, fixture.db).export(Uri.fromFile(file))
        val result = BackupImporter(context, fixture.db).stage(Uri.fromFile(file))
        assertTrue(result.toString(), result is StagingResult.Ready)
        listOf("event", "event_person", "event_purchase", "event_share").forEach { table ->
            assertTrue(table, rowsOf(table, file).isNotEmpty())
            assertEquals(rowsOf(table, file), rowsOf(table, staged))
        }
    }

    @Test
    fun aBackupWithSplitsButNoEventsRestores() = runBlocking {
        val name = "event-backup-v8"
        helper.createDatabase(name, 8).close()
        context.getDatabasePath(name).copyTo(file, overwrite = true)
        val result = BackupImporter(context, fixture.db).stage(Uri.fromFile(file))
        assertEquals(result.toString(), 8, (result as? StagingResult.Ready)?.upgradedFrom)
        assertEquals(0, rowsOf("event", staged).size)
    }

    private fun broken(sql: String, check: String) {
        val db = fixture.db.openHelper.writableDatabase
        db.beginTransaction()
        try {
            db.execSQL("INSERT INTO event (name, code, created_at) VALUES ('Other', 'zzzz', 1)")
            assertEquals(emptyList<String>(), InvariantChecker.check(db))
            db.execSQL(sql)
            assertTrue("$sql: ${InvariantChecker.check(db)}", InvariantChecker.checkDetailed(db).any { it.check == check })
        } finally {
            db.endTransaction()
        }
    }

    @Test
    fun brokenEventsAreFound() {
        val theirs = "WHERE payer_id IS NOT NULL"
        broken("UPDATE event_purchase SET amount_minor = 5 WHERE operation_id IS NOT NULL", "event purchase shape")
        broken("UPDATE event_purchase SET payer_id = NULL $theirs", "event purchase shape")
        broken("UPDATE event_purchase SET occurred_at = NULL $theirs", "event purchase shape")
        broken("UPDATE event_purchase SET only_mine = 2", "event purchase shape")
        broken("UPDATE event_purchase SET expense_id = ${fixture.repayment} WHERE expense_id IS NOT NULL", "event purchase is not an expense")
        broken("UPDATE event_purchase SET my_share_minor = 1 WHERE my_share_minor IS NOT NULL", "event shares differ from total")
        broken("UPDATE event_share SET share_minor = -share_minor", "event shares differ from total")
        broken("UPDATE event_purchase SET my_share_minor = NULL $theirs", "event shares differ from total")
        broken("UPDATE event_purchase SET amount_minor = 1.5 $theirs", "event storage class")
        broken(
            "UPDATE event_person SET event_id = (SELECT MAX(id) FROM event) WHERE account_id IS NULL OR name = 'Vadym'",
            "event person of another event",
        )
    }

    @Test
    fun aBrokenEventIsNotRestored() = runBlocking {
        fixture.db.openHelper.writableDatabase.execSQL("UPDATE event_purchase SET my_share_minor = 1 WHERE my_share_minor IS NOT NULL")
        BackupExporter(context, fixture.db).export(Uri.fromFile(file))
        val result = BackupImporter(context, fixture.db).stage(Uri.fromFile(file)) as StagingResult.Rejected
        assertEquals(ImportFailure.INVARIANT_VIOLATIONS, result.failure)
        assertTrue(result.problems.toString(), result.problems.any { "New Year, 2027" in it.subject })
    }
}
