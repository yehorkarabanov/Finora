package com.yehor.finora

import android.net.Uri
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.dataio.BackupExporter
import com.yehor.finora.data.dataio.BackupImporter
import com.yehor.finora.data.dataio.CsvExporter
import com.yehor.finora.data.dataio.PendingImportApplier
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.domain.dataio.ImportFailure
import com.yehor.finora.domain.dataio.StagingResult
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import java.io.File
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Shared expenses in the CSV file and in a backup. */
class SplitExportTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val fixture = SplitFixture()
    private val file = File(context.cacheDir, "split-export-test").apply { createNewFile() }

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), FinoraDatabase::class.java)

    @Before
    fun setUp() = runBlocking { fixture.december(); Unit }

    @After
    fun tearDown() {
        fixture.close()
        file.delete()
        val databases = context.getDatabasePath(FinoraDatabase.FILE_NAME).parentFile
        listOf("", "-wal", "-shm").forEach { File(databases, PendingImportApplier.STAGING_DB_NAME + it).delete() }
    }

    private fun csv(filter: TransactionFilter): Pair<Int, List<Map<String, String>>> = runBlocking {
        val result = CsvExporter(context, fixture.db, fixture.categories).export(filter, Uri.fromFile(file), "f.csv", ZoneOffset.UTC)
        val lines = file.readText().removePrefix("\uFEFF").trim().lines().map { it.trim().split(",") }
        assertEquals(listOf("updated_at_utc", "my_share", "split_of", "payment", "event"), lines.first().takeLast(5))
        result.count to lines.drop(1).map { lines.first().zip(it).toMap() }
    }

    @Test
    fun csv() {
        val (count, rows) = csv(TransactionFilter())
        assertEquals(4, count)
        assertEquals(listOf("EXPENSE", "EXPENSE", "SHARE", "SHARE", "EXPENSE", "SHARE", "TRANSFER"), rows.map { it["type"] })
        val id = "${fixture.restaurant}"
        val bill = rows.first { it["id"] == id }
        assertEquals(listOf("Main card", "-180.00", "PLN", "-60.00", ""), listOf("account", "amount", "currency", "my_share", "split_of").map { bill[it] })
        val shares = rows.filter { it["split_of"] == id }
        assertEquals(listOf("Denys", "Anna"), shares.map { it["account"] })
        shares.forEach { share ->
            assertEquals(listOf("", "60.00", "PLN", ""), listOf("id", "amount", "currency", "my_share").map { share[it] })
            listOf("date", "time", "category", "tags", "description").forEach { assertEquals(it, bill[it], share[it]) }
        }
        assertEquals(-100.0, rows.sumOf { it["my_share"]!!.toDoubleOrNull() ?: 0.0 }, 0.0)
        assertEquals("", rows.last()["my_share"])
    }

    @Test
    fun csvOfADebtHasTheWholeExpense() {
        val (count, rows) = csv(TransactionFilter(accountIds = setOf(fixture.anna)))
        assertEquals(1, count)
        assertEquals(listOf("EXPENSE", "SHARE", "SHARE"), rows.map { it["type"] })
    }

    private fun rowsOf(table: String, database: File): List<List<String?>> =
        android.database.sqlite.SQLiteDatabase.openDatabase(database.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT * FROM $table ORDER BY 1, 2", null).use { c ->
                buildList { while (c.moveToNext()) add(List(c.columnCount) { c.getString(it) }) }
            }
        }

    private val staged get() = File(context.getDatabasePath(FinoraDatabase.FILE_NAME).parentFile, PendingImportApplier.STAGING_DB_NAME)

    @Test
    fun backupKeepsTheShares() = runBlocking {
        with(fixture) {
            rate("EUR", "PLN", "4.27")
            val revolut = account("Revolut", currency = "EUR", type = "BANK")
            transactions.create(draft(4_000, split = SplitDraft(ShareRule.Fraction(2), listOf(SplitPerson(denys))), payer = revolut))
            BackupExporter(context, db).export(Uri.fromFile(file))
            assertTrue(BackupImporter(context, db).stage(Uri.fromFile(file)) is StagingResult.Ready)
            listOf("expense_split", "expense_share", "ledger_entry").forEach { table ->
                assertTrue(table, rowsOf(table, file).isNotEmpty())
                assertEquals(rowsOf(table, file), rowsOf(table, staged))
            }
        }
    }

    @Test
    fun brokenSharesAreRefused() = runBlocking {
        fixture.db.openHelper.writableDatabase.execSQL("UPDATE expense_split SET my_share_minor = 1")
        BackupExporter(context, fixture.db).export(Uri.fromFile(file))
        val result = BackupImporter(context, fixture.db).stage(Uri.fromFile(file))
        assertEquals(ImportFailure.INVARIANT_VIOLATIONS, (result as StagingResult.Rejected).failure)
    }

    @Test
    fun olderBackupRestoresWithoutShares() = runBlocking {
        val name = "split-backup-v7"
        helper.createDatabase(name, 7).close()
        context.getDatabasePath(name).copyTo(file, overwrite = true)
        val result = BackupImporter(context, fixture.db).stage(Uri.fromFile(file))
        assertEquals(result.toString(), 7, (result as? StagingResult.Ready)?.upgradedFrom)
        assertEquals(0, rowsOf("expense_split", staged).size)
    }
}
