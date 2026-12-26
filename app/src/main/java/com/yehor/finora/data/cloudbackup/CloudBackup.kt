package com.yehor.finora.data.cloudbackup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.core.content.edit
import com.yehor.finora.data.dataio.DatabaseSnapshot
import com.yehor.finora.data.dataio.ProcessRestarter
import com.yehor.finora.data.db.FinoraDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.util.zip.GZIPOutputStream
import javax.inject.Inject

/** What the Data screen says about the copy in the Google backup. */
data class CloudBackupStatus(
    val enabled: Boolean,
    /** When Android last took a copy from this phone, and its size; null before the first one. */
    val copiedAt: Long? = null,
    val sizeBytes: Long = 0,
    /** The last copy did not fit, so an older one is kept. */
    val tooLarge: Boolean = false,
)

/**
 * The files that Android's own Google backup carries, and the only ones: `data_extraction_rules.xml` names
 * [DIRECTORY]. Android decides when to copy them (about once a day, while the phone charges on Wi-Fi), encrypts them
 * with the phone's screen lock and puts them back when the app is installed again. [FinoraBackupAgent] refreshes them
 * right before each copy, [CloudRestore] opens them after an install.
 *
 * Works without Hilt: Android runs the agent in a process of its own kind.
 */
class CloudBackup @Inject constructor(@ApplicationContext private val context: Context) {

    private val prefs = context.getSharedPreferences("cloud_backup", Context.MODE_PRIVATE)
    private val directory = File(context.filesDir, DIRECTORY)

    internal val snapshot = File(directory, "finora-snapshot.db.gz")

    /**
     * Sent instead of a snapshot when there is deliberately nothing to keep (switched off, or all data deleted). Android
     * keeps only the last copy, so this replaces the older one; an empty directory would leave it in the cloud.
     */
    internal val emptyMarker = File(directory, "empty")

    internal val database: File = context.getDatabasePath(FinoraDatabase.FILE_NAME)

    /** On until the user turns it off: it has to work for someone who never opened this screen. */
    val enabled: Boolean get() = prefs.getBoolean(KEY_ENABLED, true)

    fun setEnabled(value: Boolean) {
        prefs.edit(commit = true) { putBoolean(KEY_ENABLED, value) }
        if (value) emptyMarker.delete() else replaceWithNothing(SWITCHED_OFF)
    }

    fun status() = CloudBackupStatus(
        enabled = enabled,
        // Not the file's own time: a restored file comes back with one in January 1970.
        copiedAt = prefs.getLong(KEY_COPIED_AT, 0).takeIf { it > 0 && snapshot.exists() },
        sizeBytes = snapshot.length(),
        tooLarge = enabled && prefs.getBoolean(KEY_TOO_LARGE, false),
    )

    /** Why the copy that came back with the app could not be opened; the user has to decide about it. */
    fun restoreFailure(): CloudRestoreFailure? = CloudRestore.failure(context)

    /** Restarts the app, which opens the copy before anything else. */
    fun retryRestore() {
        CloudRestore.retryAtNextStart(context)
        ProcessRestarter.restart(context)
    }

    fun giveUpRestore() = CloudRestore.giveUp(context)

    /** "Delete all data": the copy goes too, or the next install would bring the data back. */
    fun onDataDeleted() = replaceWithNothing(DATA_DELETED)

    private fun replaceWithNothing(reason: String) {
        snapshot.delete()
        prefs.edit(commit = true) {
            remove(KEY_TOO_LARGE)
            remove(KEY_COPIED_AT)
        }
        directory.mkdirs()
        emptyMarker.writeText(reason)
    }

    /** Whether the backup that was put back came from a phone where the user had switched it off. */
    internal fun adoptSwitchedOff() {
        if (emptyMarker.exists() && emptyMarker.readText() == SWITCHED_OFF) {
            prefs.edit(commit = true) { putBoolean(KEY_ENABLED, false) }
        }
    }

    /**
     * Brings [snapshot] up to date. Without accounts it stays as it is: after an install that could not restore, an empty
     * app must not replace the good copy. Nor must anything else while that copy still waits to be opened.
     */
    fun refresh() {
        if (!enabled || !database.exists() || CloudRestore.isPending(context)) return
        val copy = File(context.cacheDir, "cloud-snapshot.db")
        // Next to the snapshot, so the rename is atomic; deleted on any failure, or it would be uploaded as well.
        val packed = File(directory, "${snapshot.name}.tmp")
        try {
            // The flag keeps the journal mode Room uses; without it the framework would switch it.
            openQuietly(database, SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.ENABLE_WRITE_AHEAD_LOGGING).use { db ->
                if (!db.hasUserData()) return
                DatabaseSnapshot.create(copy, db::execSQL)
            }
            directory.mkdirs()
            copy.inputStream().use { input -> GZIPOutputStream(packed.outputStream()).use(input::copyTo) }
            val fits = packed.length() <= MAX_BYTES
            prefs.edit(commit = true) { putBoolean(KEY_TOO_LARGE, !fits) }
            if (!fits) return
            if (!packed.renameTo(snapshot)) throw IOException("Could not replace the snapshot")
            prefs.edit(commit = true) { putLong(KEY_COPIED_AT, System.currentTimeMillis()) }
            emptyMarker.delete()
        } finally {
            copy.delete()
            packed.delete()
        }
    }

    internal companion object {
        /** Under `files/`. The same name is in `res/xml/data_extraction_rules.xml`. */
        const val DIRECTORY = "cloud-backup"

        /** Android's limit is 25 MB, and it says nothing when an app is over it. About 200,000 transactions. */
        const val MAX_BYTES = 20L * 1024 * 1024

        private const val KEY_ENABLED = "enabled"
        private const val KEY_TOO_LARGE = "too_large"
        private const val KEY_COPIED_AT = "copied_at"
        private const val SWITCHED_OFF = "off"
        private const val DATA_DELETED = "deleted"
    }
}

/** Every transaction needs an account, so one account is what "the user has data" means. */
internal fun SQLiteDatabase.hasUserData(): Boolean =
    rawQuery("SELECT EXISTS(SELECT 1 FROM account)", null).use { it.moveToFirst() && it.getInt(0) == 1 }

/** The framework's default error handler deletes a corrupt database; this one leaves the file alone. */
internal fun openQuietly(file: File, flags: Int): SQLiteDatabase = SQLiteDatabase.openDatabase(file.path, null, flags) {}
