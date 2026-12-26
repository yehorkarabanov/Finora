package com.yehor.finora.cloudbackup

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.cloudbackup.CloudBackup
import com.yehor.finora.data.cloudbackup.CloudRestore
import com.yehor.finora.data.cloudbackup.CloudRestoreFailure
import com.yehor.finora.data.dataio.ImportOutcomeStore
import com.yehor.finora.data.db.AccountEntity
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.FinoraDatabaseFactory
import com.yehor.finora.domain.dataio.ImportOutcome
import com.yehor.finora.domain.model.AccountStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.zip.GZIPOutputStream

/** The way of the data: one phone's database → the directory Android copies → another phone's database. */
class CloudBackupTest {

    @get:Rule
    val migrations = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), FinoraDatabase::class.java)

    private val target = InstrumentationRegistry.getInstrumentation().targetContext
    private val root = File(target.cacheDir, "cloud-backup-test")

    /** A phone of its own: every path and setting is inside [root], so the installed app is not touched. */
    private inner class Phone(private val name: String) : ContextWrapper(target) {
        private val home = File(root, name).apply { mkdirs() }

        override fun getApplicationContext(): Context = this
        override fun getFilesDir() = File(home, "files").apply { mkdirs() }
        override fun getCacheDir() = File(home, "cache").apply { mkdirs() }
        override fun getDatabasePath(db: String) = File(home, "databases/$db").also { it.parentFile?.mkdirs() }
        override fun getSharedPreferences(prefs: String, mode: Int): SharedPreferences =
            super.getSharedPreferences("test-$name-$prefs", mode)

        val backup get() = CloudBackup(this)
        val outcome get() = ImportOutcomeStore.consume(getDatabasePath(FinoraDatabase.FILE_NAME).parentFile!!)

        fun <T> database(block: suspend (FinoraDatabase) -> T): T {
            val db = FinoraDatabaseFactory.build(this, FinoraDatabase.FILE_NAME)
            return try { runBlocking { block(db) } } finally { db.close() }
        }

        fun addAccount(accountName: String) = database { db ->
            db.accountDao().insert(
                AccountEntity(
                    name = accountName, currencyCode = "PLN", type = "CASH", icon = null, color = null,
                    description = null, status = AccountStatus.ACTIVE, createdAt = 0,
                ),
            )
        }

        fun accounts(): List<String> = database { db -> db.accountDao().observeAll().first().map { it.name } }

        /** What Android does between two phones: copies the directory, then the app starts. */
        fun receive(from: Phone) {
            File(from.filesDir, CloudBackup.DIRECTORY).copyRecursively(File(filesDir, CloudBackup.DIRECTORY), overwrite = true)
            CloudRestore.onFilesRestored(this)
            CloudRestore.run(this)
        }
    }

    private val old = Phone("old")
    private val new = Phone("new")

    @After
    fun tearDown() {
        root.deleteRecursively()
        listOf(old, new).forEach { it.getSharedPreferences("cloud_backup", Context.MODE_PRIVATE).edit().clear().commit() }
    }

    @Test
    fun theDataComesBackOnANewPhone() {
        old.addAccount("Wallet")
        old.backup.refresh()
        assertTrue(old.backup.status().copiedAt != null)

        new.receive(from = old)

        assertEquals(listOf("Wallet"), new.accounts())
        assertNull("nothing was copied from this phone yet", new.backup.status().copiedAt)
        val outcome = new.outcome!!
        assertTrue(outcome.success)
        assertEquals(ImportOutcome.REASON_CLOUD, outcome.reason)
        assertEquals(1, outcome.summary?.accounts)
    }

    @Test
    fun theCopyHasWhatIsStillInTheWriteAheadLog() = old.database { db ->
        // The database is open and has not been checkpointed, as when Android runs the backup at night.
        db.accountDao().insert(
            AccountEntity(name = "Fresh", currencyCode = "PLN", type = "CASH", icon = null, color = null, description = null, status = AccountStatus.ACTIVE, createdAt = 0),
        )
        old.backup.refresh()
        new.receive(from = old)
        assertEquals(listOf("Fresh"), new.accounts())
        // And the open database still works afterwards.
        assertEquals(1, db.accountDao().observeAll().first().size)
    }

    @Test
    fun onlyTheSnapshotIsInTheDirectory() {
        old.addAccount("Wallet")
        old.backup.refresh()
        assertEquals(listOf(old.backup.snapshot.name), File(old.filesDir, CloudBackup.DIRECTORY).list()!!.toList())
    }

    @Test
    fun dataAlreadyInTheAppWins() {
        old.addAccount("Old")
        old.backup.refresh()
        new.addAccount("New")
        new.receive(from = old)
        assertEquals(listOf("New"), new.accounts())
        assertNull(new.outcome)
    }

    @Test
    fun aDatabaseWithoutAccountsIsReplaced() {
        old.addAccount("Old")
        old.backup.refresh()
        new.database { it.accountDao().observeAll().first() } // The app was opened once and left empty.
        new.receive(from = old)
        assertEquals(listOf("Old"), new.accounts())
    }

    @Test
    fun anEmptyAppDoesNotReplaceTheGoodCopy() {
        old.addAccount("Old")
        old.backup.refresh()
        File(old.filesDir, CloudBackup.DIRECTORY).copyRecursively(File(new.filesDir, CloudBackup.DIRECTORY))
        new.database { it.accountDao().observeAll().first() }
        val before = new.backup.snapshot.readBytes()
        new.backup.refresh()
        assertTrue(before.contentEquals(new.backup.snapshot.readBytes()))
    }

    @Test
    fun switchedOffReplacesTheCopyAndStaysOffOnTheNewPhone() {
        old.addAccount("Wallet")
        old.backup.refresh()
        old.backup.setEnabled(false)
        old.backup.refresh()
        assertFalse(old.backup.snapshot.exists())
        // Something must go up, or Android keeps the older copy.
        assertTrue(old.backup.emptyMarker.exists())

        new.receive(from = old)
        assertEquals(emptyList<String>(), new.accounts())
        assertFalse(new.backup.enabled)
    }

    @Test
    fun switchedOnAgainMakesACopy() {
        old.addAccount("Wallet")
        old.backup.setEnabled(false)
        old.backup.setEnabled(true)
        old.backup.refresh()
        assertTrue(old.backup.snapshot.exists())
        assertFalse(old.backup.emptyMarker.exists())
    }

    @Test
    fun deletedDataDoesNotComeBack() {
        old.addAccount("Wallet")
        old.backup.refresh()
        old.backup.onDataDeleted()
        new.receive(from = old)
        assertEquals(emptyList<String>(), new.accounts())
        assertTrue("the switch is not touched", new.backup.enabled)
    }

    @Test
    fun aCopyFromAnOlderVersionIsUpgraded() {
        val name = "cloud-backup-v7"
        migrations.createDatabase(name, 7).apply {
            execSQL("INSERT INTO currency (code, scale, symbol, name) VALUES ('PLN', 2, 'zl', 'Zloty')")
            execSQL("INSERT INTO account (id, name, currency_code, type, status, created_at, position) VALUES (1, 'Seven', 'PLN', 'BANK', 'ACTIVE', 1, 0)")
            query("PRAGMA journal_mode = DELETE").use { it.moveToFirst() }
            close()
        }
        old.backup.snapshot.parentFile!!.mkdirs()
        target.getDatabasePath(name).inputStream().use { input ->
            GZIPOutputStream(old.backup.snapshot.outputStream()).use(input::copyTo)
        }
        new.receive(from = old)
        assertEquals(listOf("Seven"), new.accounts())
    }

    @Test
    fun aDamagedCopyIsReportedAndTheAppStartsEmpty() {
        old.backup.snapshot.apply { parentFile!!.mkdirs(); writeText("not a backup") }
        new.receive(from = old)
        assertEquals(emptyList<String>(), new.accounts())
        assertEquals(CloudRestoreFailure.UNREADABLE, new.backup.restoreFailure())
        assertNull(new.outcome)
    }

    @Test
    fun aFailedCopyIsKeptAndTriedAgainAtTheNextStart() {
        old.addAccount("Wallet")
        old.backup.refresh()
        val good = old.backup.snapshot.readBytes()
        old.backup.snapshot.writeBytes(good.copyOf(good.size / 2))
        new.receive(from = old)
        assertEquals(CloudRestoreFailure.UNREADABLE, new.backup.restoreFailure())

        // Whatever is in the app by then, the next Google backup must not replace the copy.
        new.addAccount("New")
        val kept = new.backup.snapshot.readBytes()
        new.backup.refresh()
        assertTrue(kept.contentEquals(new.backup.snapshot.readBytes()))

        new.getDatabasePath(FinoraDatabase.FILE_NAME).delete()
        new.backup.snapshot.writeBytes(good)
        CloudRestore.run(new)
        assertEquals(listOf("Wallet"), new.accounts())
        assertNull(new.backup.restoreFailure())
    }

    @Test
    fun aCopyOfANewerVersionSaysSo() {
        old.addAccount("Wallet")
        old.database { it.openHelper.writableDatabase.execSQL("PRAGMA user_version = 999") }
        old.backup.snapshot.parentFile!!.mkdirs()
        old.getDatabasePath(FinoraDatabase.FILE_NAME).inputStream().use { input -> GZIPOutputStream(old.backup.snapshot.outputStream()).use(input::copyTo) }
        new.receive(from = old)
        assertEquals(CloudRestoreFailure.NEWER_VERSION, new.backup.restoreFailure())
    }

    @Test
    fun goingOnWithoutTheCopyLetsNewDataReplaceIt() {
        old.backup.snapshot.apply { parentFile!!.mkdirs(); writeText("not a backup") }
        new.receive(from = old)
        assertEquals("the app is open while it asks", emptyList<String>(), new.accounts())
        new.backup.giveUpRestore()
        assertNull(new.backup.restoreFailure())
        CloudRestore.run(new)
        assertNull("it is not tried again", new.backup.restoreFailure())
        new.addAccount("New")
        new.backup.refresh()
        assertTrue(new.backup.status().copiedAt != null)
    }

    @Test
    fun anAttemptThatEndedTheAppIsNotRepeatedByItself() {
        old.addAccount("Wallet")
        old.backup.refresh()
        File(old.filesDir, CloudBackup.DIRECTORY).copyRecursively(File(new.filesDir, CloudBackup.DIRECTORY))
        File(new.filesDir, "cloud-backup-restored").writeText("trying")
        repeat(2) { CloudRestore.run(new) }
        assertEquals(CloudRestoreFailure.UNREADABLE, new.backup.restoreFailure())
        assertFalse(new.getDatabasePath(FinoraDatabase.FILE_NAME).exists())

        CloudRestore.retryAtNextStart(new)
        CloudRestore.run(new)
        assertEquals(listOf("Wallet"), new.accounts())
    }
}
