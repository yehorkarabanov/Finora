package com.yehor.finora.data.dataio

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.domain.dataio.ImportFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.util.UUID

data class BackupExportResult(val fileName: String, val sizeBytes: Long)

class BackupException(val failure: ImportFailure, message: String) : Exception(message)

class BackupExporter(
    private val context: Context,
    private val db: FinoraDatabase,
) {

    suspend fun export(destination: Uri, fileName: String = "Finora-backup.db"): BackupExportResult =
        withContext(Dispatchers.IO) {
            val liveDbFile = context.getDatabasePath(FinoraDatabase.FILE_NAME)
            val liveSize = if (liveDbFile.exists()) liveDbFile.length() else 0L
            val requiredCache = (liveSize * 1.1).toLong() + (1024 * 1024)

            if (context.cacheDir.usableSpace < requiredCache) {
                throw BackupException(ImportFailure.NOT_ENOUGH_SPACE, "Not enough space in cache for backup snapshot")
            }

            val exportDir = File(context.cacheDir, "export").apply { mkdirs() }
            exportDir.listFiles()?.forEach { it.delete() }

            val tempFile = File(exportDir, "backup-${UUID.randomUUID()}.db")
            if (tempFile.exists()) tempFile.delete()

            var destinationTouched = false

            try {
                // Steps 2 and 3: a checked copy
                DatabaseSnapshot.create(tempFile, db.openHelper.writableDatabase::execSQL)

                // Step 4: Stream to destination
                destinationTouched = true
                val outStream = context.contentResolver.openOutputStream(destination, "wt")
                    ?: throw BackupException(ImportFailure.UNREADABLE, "Could not open output stream for destination")

                var bytesWritten = 0L
                outStream.use { out ->
                    FileInputStream(tempFile).use { input ->
                        val buffer = ByteArray(65536)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            out.write(buffer, 0, read)
                            bytesWritten += read
                        }
                    }
                    out.flush()
                }

                if (bytesWritten != tempFile.length()) {
                    throw BackupException(ImportFailure.UNREADABLE, "Incomplete write to destination")
                }

                BackupExportResult(fileName, bytesWritten)
            } catch (e: Exception) {
                if (destinationTouched) {
                    try {
                        DocumentsContract.deleteDocument(context.contentResolver, destination)
                    } catch (_: Exception) {
                        // Best effort cleanup
                    }
                }
                throw e
            } finally {
                if (tempFile.exists()) {
                    tempFile.delete()
                }
            }
        }
}
