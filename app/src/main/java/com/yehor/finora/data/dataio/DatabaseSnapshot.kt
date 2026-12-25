package com.yehor.finora.data.dataio

import android.database.sqlite.SQLiteDatabase
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.domain.dataio.ImportFailure
import com.yehor.finora.domain.dataio.KnownSchemas
import java.io.File
import java.io.FileInputStream
import java.nio.charset.StandardCharsets

/** A checked copy of the database in one file. The live file alone may be behind its write-ahead log. */
internal object DatabaseSnapshot {

    /** Writes [target] through [execute], a connection to the live database, and checks the result. */
    fun create(target: File, execute: (sql: String, args: Array<Any>) -> Unit) {
        target.delete() // VACUUM INTO refuses an existing file.
        execute("VACUUM INTO ?", arrayOf(target.absolutePath))
        verify(target, versions = FinoraDatabase.VERSION..FinoraDatabase.VERSION)
    }

    /** Throws a [BackupException] and deletes [file] unless it is an intact Finora database of one of [versions]. */
    fun verify(file: File, versions: IntRange) {
        try {
            check(file, versions)
        } catch (e: Exception) {
            file.delete()
            throw e as? BackupException ?: BackupException(ImportFailure.CORRUPT, "Snapshot unreadable: ${e.message}")
        }
    }

    private fun check(file: File, versions: IntRange) {
        if (!file.exists() || file.length() < 16) {
            throw BackupException(ImportFailure.CORRUPT, "Snapshot is missing or empty")
        }

        val header = ByteArray(16)
        FileInputStream(file).use { it.read(header) }
        if (String(header, StandardCharsets.US_ASCII) != "SQLite format 3\u0000") {
            throw BackupException(ImportFailure.NOT_SQLITE, "Snapshot header is not SQLite")
        }

        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY) { /* Keep a corrupt file. */ }.use { db ->
            val version = db.rawQuery("PRAGMA user_version", null).use { c -> if (c.moveToFirst()) c.getInt(0) else -1 }
            if (version > versions.last) {
                throw BackupException(ImportFailure.NEWER_VERSION, "Snapshot user_version ($version) > ${versions.last}")
            }
            if (version !in versions) {
                throw BackupException(ImportFailure.UNKNOWN_SCHEMA, "Snapshot user_version ($version) not in $versions")
            }

            val identity = db.rawQuery("SELECT identity_hash FROM room_master_table", null).use { c ->
                if (c.moveToFirst() && c.count == 1) c.getString(0) else null
            }
            if (identity != KnownSchemas.identityHashes[version]) {
                throw BackupException(ImportFailure.UNKNOWN_SCHEMA, "Snapshot identity hash mismatch")
            }

            val quickCheck = db.rawQuery("PRAGMA quick_check", null).use { c -> if (c.moveToFirst()) c.getString(0) else "error" }
            if (quickCheck != "ok") {
                throw BackupException(ImportFailure.CORRUPT, "Snapshot quick_check failed: $quickCheck")
            }
        }
    }
}
