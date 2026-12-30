package com.yehor.finora.ui.data

import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.domain.dataio.BackupFileNames
import com.yehor.finora.domain.dataio.ImportFailure
import com.yehor.finora.domain.dataio.ImportReportFormatter
import com.yehor.finora.ui.security.rememberFileLauncher
import java.time.ZoneId

/** The copy in a file: [save] and [bringBack] ask the phone where, [saveFirst] is offered before what is in the app is replaced. */
internal class BackupFiles(val save: () -> Unit, val bringBack: () -> Unit, val saveFirst: () -> Unit)

private const val BACKUP_TYPE = "application/vnd.sqlite3"

@Composable
internal fun rememberBackupFiles(viewModel: DataViewModel): BackupFiles {
    fun name() = BackupFileNames.backup(System.currentTimeMillis(), ZoneId.systemDefault())
    val save = rememberFileLauncher(ActivityResultContracts.CreateDocument(BACKUP_TYPE)) { viewModel.exportBackup(it, name()) }
    val saveFirst = rememberFileLauncher(ActivityResultContracts.CreateDocument(BACKUP_TYPE)) { viewModel.backUpCurrentFirst(it, name()) }
    val open = rememberFileLauncher(ActivityResultContracts.OpenDocument()) { viewModel.stageRestore(it) }
    return BackupFiles(
        save = { save.launch(name()) },
        bringBack = { open.launch(arrayOf(BACKUP_TYPE, "application/x-sqlite3", "application/octet-stream")) },
        saveFirst = { saveFirst.launch(name()) },
    )
}

/** What is asked and said over the page while a file is brought back. */
@Composable
internal fun RestoreSteps(restore: RestoreState, files: BackupFiles, viewModel: DataViewModel) {
    when (val res = restore) {
        is RestoreState.Validating -> RestoreProgressDialog(
            title = stringResource(
                when (res.step) {
                    "Copying" -> R.string.data_restore_step_copying
                    "Checking structure" -> R.string.data_restore_step_checking_structure
                    "Upgrading" -> R.string.data_restore_step_upgrading
                    else -> R.string.data_restore_step_checking_data
                },
            ),
            note = null,
            onCancel = { viewModel.cancelRestore() },
        )
        is RestoreState.Rejected -> RestoreRejectedDialog(
            headline = stringResource(
                when (res.failure) {
                    ImportFailure.UNREADABLE -> R.string.import_failure_unreadable
                    ImportFailure.TOO_LARGE -> R.string.import_failure_too_large
                    ImportFailure.NOT_ENOUGH_SPACE -> R.string.import_failure_not_enough_space
                    ImportFailure.NOT_SQLITE -> R.string.import_failure_not_sqlite
                    ImportFailure.NOT_FINORA -> R.string.import_failure_not_finora
                    ImportFailure.NEWER_VERSION -> R.string.import_failure_newer_version
                    ImportFailure.UNKNOWN_SCHEMA -> R.string.import_failure_unknown_schema
                    ImportFailure.UNSAFE_OBJECTS -> R.string.import_failure_unsafe_objects
                    ImportFailure.CORRUPT -> R.string.import_failure_corrupt
                    ImportFailure.FOREIGN_KEY_VIOLATIONS -> R.string.import_failure_foreign_key_violations
                    ImportFailure.MIGRATION_FAILED -> R.string.import_failure_migration_failed
                    ImportFailure.UNEXPECTED_OBJECTS -> R.string.import_failure_unexpected_objects
                    ImportFailure.CURRENCY_MISMATCH -> R.string.import_failure_currency_mismatch
                    ImportFailure.BALANCE_OVERFLOW -> R.string.import_failure_balance_overflow
                    ImportFailure.INVARIANT_VIOLATIONS -> R.string.import_failure_invariant_violations
                },
            ),
            problems = if (res.problems.isEmpty()) emptyList() else ImportReportFormatter.format(res.problems, res.totalProblems),
            onChooseAnother = {
                viewModel.cancelRestore()
                files.bringBack()
            },
            onClose = { viewModel.cancelRestore() },
        )
        is RestoreState.Preview -> RestorePreviewDialog(
            current = res.currentSummary,
            incoming = res.ready.summary,
            upgradedFrom = res.ready.upgradedFrom,
            backedUpFirst = res.backedUpFirst,
            onBackUpFirst = files.saveFirst,
            onReplace = { viewModel.confirmRestore() },
            onCancel = { viewModel.cancelRestore() },
        )
        is RestoreState.Restarting -> RestoreProgressDialog(
            title = stringResource(R.string.data_restore_restarting),
            note = stringResource(R.string.data_restore_restarting_note),
            onCancel = null,
        )
        RestoreState.Idle -> Unit
    }
}
