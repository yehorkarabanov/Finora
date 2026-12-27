package com.yehor.finora.data.repo

import android.content.Context
import android.net.Uri
import com.yehor.finora.data.capture.PaymentInbox
import com.yehor.finora.data.cloudbackup.CloudBackup
import com.yehor.finora.data.dataio.BackupExportResult
import com.yehor.finora.data.dataio.BackupExporter
import com.yehor.finora.data.dataio.BackupImporter
import com.yehor.finora.data.dataio.CsvExportResult
import com.yehor.finora.data.dataio.CsvExporter
import com.yehor.finora.data.dataio.DataSummaryReader
import com.yehor.finora.data.dataio.ImportOutcomeStore
import com.yehor.finora.data.dataio.PendingImportApplier
import com.yehor.finora.data.dataio.ProcessRestarter
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.settings.DefaultCategoryNames
import com.yehor.finora.domain.dataio.DataSummary
import com.yehor.finora.domain.dataio.ImportOutcome
import com.yehor.finora.domain.dataio.StagingResult
import com.yehor.finora.domain.operation.TransactionFilter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: FinoraDatabase,
    private val categoryRepository: CategoryRepository,
    private val defaultCategoryNames: DefaultCategoryNames,
) {

    val operationLock = Mutex()

    suspend fun getLiveSummary(): DataSummary = withContext(Dispatchers.IO) {
        val liveFile = context.getDatabasePath(FinoraDatabase.FILE_NAME)
        val size = if (liveFile.exists()) liveFile.length() else 0L
        DataSummaryReader.read(db.openHelper.readableDatabase, size, FinoraDatabase.VERSION)
    }

    /** When each income and expense since [from] happened. */
    suspend fun getOperationTimes(from: Long): List<Long> = db.operationDao().occurredSince(from)

    suspend fun exportBackup(destination: Uri, fileName: String): Result<BackupExportResult> =
        operationLock.withLock {
            runCatching {
                BackupExporter(context, db).export(destination, fileName)
            }
        }

    suspend fun stageBackup(source: Uri, onProgress: (String) -> Unit = {}): StagingResult =
        operationLock.withLock {
            BackupImporter(context, db, defaultCategoryNames::display).stage(source, onProgress)
        }

    suspend fun commitBackup(ready: StagingResult.Ready): Result<Unit> =
        operationLock.withLock {
            runCatching {
                BackupImporter(context, db).commit(ready)
            }
        }

    suspend fun exportCsv(
        filter: TransactionFilter,
        destination: Uri,
        fileName: String,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Result<CsvExportResult> =
        operationLock.withLock {
            runCatching {
                CsvExporter(context, db, categoryRepository).export(filter, destination, fileName, zone)
            }
        }

    /**
     * Deletes everything: leaves a wipe marker and restarts the process, and
     * [PendingImportApplier.run] deletes the database before Room opens it again. The new database
     * is seeded like a fresh install. Returns only on failure (the restart ends the process).
     */
    suspend fun wipeAllData(): Result<Unit> =
        operationLock.withLock {
            runCatching {
                val marker = withContext(Dispatchers.IO) {
                    CloudBackup(context).onDataDeleted()
                    PaymentInbox.delete(context)
                    val dbDir = context.getDatabasePath(FinoraDatabase.FILE_NAME).parentFile
                        ?: File(context.applicationInfo.dataDir, "databases")
                    dbDir.mkdirs()
                    File(dbDir, PendingImportApplier.WIPE_MARKER_FILE_NAME).apply { writeText("1") }
                }
                try {
                    ProcessRestarter.restart(context)
                } catch (e: Exception) {
                    // Reported as failed, so it must not happen later on its own at the next cold start.
                    marker.delete()
                    throw e
                }
            }
        }

    fun consumeOutcome(): ImportOutcome? {
        val dbDir = context.getDatabasePath(FinoraDatabase.FILE_NAME).parentFile
            ?: File(context.applicationInfo.dataDir, "databases")
        return ImportOutcomeStore.consume(dbDir)
    }
}
