package com.yehor.finora.data.cloudbackup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.yehor.finora.data.dataio.DataSummaryReader
import com.yehor.finora.data.dataio.DatabaseSnapshot
import com.yehor.finora.data.dataio.PendingImportApplier
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.domain.dataio.ImportOutcome
import java.io.File
import java.io.IOException
import java.util.zip.GZIPInputStream

/**
 * Opens the copy that Android put back with the app, before Room opens the database. An older copy is upgraded by the
 * usual migrations. Data that is already in the app always wins.
 */
internal object CloudRestore {

    private const val TAG = "CloudRestore"

    /** Written by the agent, outside the backed-up directory: Android has just put files back. */
    private fun restoredMarker(context: Context) = File(context.filesDir, "cloud-backup-restored")

    fun onFilesRestored(context: Context) {
        restoredMarker(context).writeText("")
    }

    fun run(context: Context) {
        val marker = restoredMarker(context)
        val backup = CloudBackup(context)
        // Without a database the app has never run here, so whatever is in the directory came from a backup.
        if (!marker.exists() && backup.database.exists()) return
        marker.delete()
        try {
            backup.adoptSwitchedOff()
            if (!backup.snapshot.exists() || hasData(backup.database)) return
            restore(backup.snapshot, backup.database)
        } catch (e: Exception) {
            Log.w(TAG, "Google backup not restored: ${e.javaClass.name}: ${e.message}")
            report(backup.database, ImportOutcome(success = false, reason = ImportOutcome.REASON_CLOUD))
        }
    }

    private fun hasData(database: File): Boolean =
        database.exists() && openQuietly(database, SQLiteDatabase.OPEN_READONLY).use { it.hasUserData() }

    private fun restore(snapshot: File, database: File) {
        val directory = database.parentFile ?: throw IOException("No database directory")
        directory.mkdirs()
        val staging = File(directory, "finora-cloud-restore.db")
        try {
            GZIPInputStream(snapshot.inputStream()).use { input -> staging.outputStream().use(input::copyTo) }
            DatabaseSnapshot.verify(staging, versions = 1..FinoraDatabase.VERSION)
            val summary = openQuietly(staging, SQLiteDatabase.OPEN_READONLY).use { DataSummaryReader.read(it, staging.length()) }
            listOf("-wal", "-shm", "-journal").forEach { File(directory, database.name + it).delete() }
            if (!staging.renameTo(database)) throw IOException("Could not move the restored database into place")
            report(database, ImportOutcome(success = true, reason = ImportOutcome.REASON_CLOUD, summary = summary))
        } finally {
            staging.delete()
        }
    }

    private fun report(database: File, outcome: ImportOutcome) {
        val directory = database.parentFile ?: return
        directory.mkdirs()
        PendingImportApplier.writeOutcome(File(directory, PendingImportApplier.OUTCOME_FILE_NAME), outcome)
    }
}
