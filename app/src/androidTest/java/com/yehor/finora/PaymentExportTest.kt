package com.yehor.finora

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.dataio.BackupExporter
import com.yehor.finora.data.dataio.BackupImporter
import com.yehor.finora.data.dataio.CsvExporter
import com.yehor.finora.data.dataio.PendingImportApplier
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.domain.dataio.ImportFailure
import com.yehor.finora.domain.dataio.StagingResult
import com.yehor.finora.domain.operation.TransactionDraft
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.domain.operation.TransactionKind
import java.io.File
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Payments in the CSV file and in a backup. */
class PaymentExportTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val fixture = PaymentFixture()
    private val file = File(context.cacheDir, "payment-export-test").apply { createNewFile() }
    private val staged get() = File(context.getDatabasePath(FinoraDatabase.FILE_NAME).parentFile, PendingImportApplier.STAGING_DB_NAME)

    @Before
    fun setUp() = runBlocking { fixture.setUp(); Unit }

    @After
    fun tearDown() {
        fixture.close()
        file.delete()
        listOf("", "-wal", "-shm").forEach { File(staged.path + it).delete() }
    }

    @Test
    fun everyPartIsARowWithThePaymentsId() = runBlocking {
        val id = fixture.rent(owed = 100_000)
        fixture.transactions.create(TransactionDraft(TransactionKind.EXPENSE, fixture.card, 1_500, fixture.rent, fixture.day(6), "Coffee"))
        CsvExporter(context, fixture.db, fixture.base.categories).export(TransactionFilter(), Uri.fromFile(file), "f.csv", ZoneOffset.UTC)
        val lines = file.readText().removePrefix("\uFEFF").trim().lines().map { it.trim().split(",") }
        assertEquals(listOf("payment", "event"), lines.first().takeLast(2))
        val rows = lines.drop(1).map { lines.first().zip(it).toMap() }
        assertEquals(
            listOf("EXPENSE Parents -3000.00 -2000.00 $id", "SHARE Denys 1000.00  ", "EXPENSE My card -1000.00 -1000.00 $id", "EXPENSE My card -15.00 -15.00 "),
            rows.map { row -> listOf("type", "account", "amount", "my_share", "payment").joinToString(" ") { row[it].orEmpty() } },
        )
    }

    private fun rowsOf(database: File): List<List<String?>> =
        android.database.sqlite.SQLiteDatabase.openDatabase(database.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT * FROM payment_part ORDER BY operation_id", null).use { c ->
                buildList { while (c.moveToNext()) add(List(c.columnCount) { c.getString(it) }) }
            }
        }

    @Test
    fun aBackupKeepsThePayment() = runBlocking {
        fixture.rent(owed = 350_000)
        BackupExporter(context, fixture.db).export(Uri.fromFile(file))
        assertTrue(BackupImporter(context, fixture.db).stage(Uri.fromFile(file)) is StagingResult.Ready)
        assertEquals(2, rowsOf(staged).size)
        assertEquals(rowsOf(file), rowsOf(staged))
    }

    @Test
    fun aBrokenPaymentIsRefused() = runBlocking {
        fixture.rent()
        fixture.db.openHelper.writableDatabase.execSQL("UPDATE payment_part SET share_minor = 1")
        BackupExporter(context, fixture.db).export(Uri.fromFile(file))
        val result = BackupImporter(context, fixture.db).stage(Uri.fromFile(file))
        assertEquals(ImportFailure.INVARIANT_VIOLATIONS, (result as StagingResult.Rejected).failure)
    }
}
