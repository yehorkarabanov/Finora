package com.yehor.finora.data.cloudbackup

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.FullBackupDataOutput
import android.os.ParcelFileDescriptor
import android.util.Log

/** Called by Android around its Google backup; see [CloudBackup]. */
class FinoraBackupAgent : BackupAgent() {

    override fun onFullBackup(data: FullBackupDataOutput) {
        try {
            CloudBackup(this).refresh()
        } catch (e: Exception) {
            // The previous snapshot is still there and goes up again.
            Log.w("FinoraBackupAgent", "Snapshot not refreshed: ${e.javaClass.name}: ${e.message}")
        }
        super.onFullBackup(data)
    }

    override fun onRestoreFinished() = CloudRestore.onFilesRestored(this)

    // Key-value backup, which the app does not use (fullBackupOnly).
    override fun onBackup(oldState: ParcelFileDescriptor?, data: BackupDataOutput?, newState: ParcelFileDescriptor?) = Unit
    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, newState: ParcelFileDescriptor?) = Unit
}
