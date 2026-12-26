package com.yehor.finora.data.cloudbackup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.system.ErrnoException
import android.system.OsConstants
import android.util.Log
import com.yehor.finora.data.dataio.BackupException
import com.yehor.finora.data.dataio.DataSummaryReader
import com.yehor.finora.data.dataio.DatabaseSnapshot
import com.yehor.finora.data.dataio.PendingImportApplier
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.domain.dataio.ImportFailure
import com.yehor.finora.domain.dataio.ImportOutcome
import java.io.File
import java.io.IOException
import java.util.zip.GZIPInputStream

/** Why the copy from the Google backup is not in the app. */
enum class CloudRestoreFailure { NEWER_VERSION, NO_SPACE, UNREADABLE }

/**
 * Opens the copy that Android put back with the app, before Room opens the database. An older copy is upgraded by the
 * usual migrations. Data that is already in the app always wins.
 *
 * A copy that could not be opened is tried again at every start, after an update of the app for example, until the user
 * decides to go on without it. Until then [CloudBackup] leaves it alone, so the good copy in the cloud is not replaced.
 */
internal object CloudRestore {

    private const val TAG = "CloudRestore"

    /** What the marker says while a copy is being opened. Found at a start, it means that the attempt ended the app. */
    private const val TRYING = "trying"

    /** After such an attempt: the next one only comes when the user asks for it, or the app would never start. */
    private const val CRASHED = "crashed"

    /**
     * Outside the backed-up directory, there while a copy waits to be opened: written by the agent when Android has just
     * put files back. After an attempt it has the name of the [CloudRestoreFailure].
     */
    private fun restoredMarker(context: Context) = File(context.filesDir, "cloud-backup-restored")

    fun onFilesRestored(context: Context) = restoredMarker(context).writeText("")

    /** Whether a copy still waits to be opened. */
    fun isPending(context: Context): Boolean = restoredMarker(context).exists()

    /** Why the last attempt failed; null when there is nothing to tell. */
    fun failure(context: Context): CloudRestoreFailure? =
        restoredMarker(context).takeIf { it.exists() }?.readText()?.let { said ->
            if (said == CRASHED) CloudRestoreFailure.UNREADABLE else CloudRestoreFailure.entries.find { it.name == said }
        }

    /** The next start tries again, also after an attempt that ended the app. */
    fun retryAtNextStart(context: Context) = onFilesRestored(context)

    /** The user goes on without the copy; it stays where it is until there is something to replace it with. */
    fun giveUp(context: Context) {
        restoredMarker(context).delete()
    }

    fun run(context: Context) {
        val marker = restoredMarker(context)
        val backup = CloudBackup(context)
        // Without a database the app has never run here, so whatever is in the directory came from a backup.
        if (!marker.exists() && backup.database.exists()) return
        if (marker.exists() && marker.readText() in setOf(TRYING, CRASHED)) {
            marker.writeText(CRASHED)
            return
        }
        marker.writeText(TRYING)
        try {
            backup.adoptSwitchedOff()
            if (backup.snapshot.exists() && !hasData(backup.database)) restore(backup.snapshot, backup.database)
            marker.delete()
        } catch (e: Exception) {
            Log.w(TAG, "Google backup not restored: ${e.javaClass.name}: ${e.message}")
            marker.writeText(reasonOf(e).name)
        }
    }

    private fun reasonOf(e: Exception): CloudRestoreFailure = when {
        e is BackupException && e.failure == ImportFailure.NEWER_VERSION -> CloudRestoreFailure.NEWER_VERSION
        generateSequence<Throwable>(e) { it.cause }.any { it is ErrnoException && it.errno == OsConstants.ENOSPC } -> CloudRestoreFailure.NO_SPACE
        else -> CloudRestoreFailure.UNREADABLE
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
