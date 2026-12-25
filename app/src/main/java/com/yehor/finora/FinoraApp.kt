package com.yehor.finora

import android.app.Application
import android.content.Context
import com.yehor.finora.data.cloudbackup.CloudRestore
import com.yehor.finora.data.dataio.PendingImportApplier
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.repo.RateRepository
import dagger.hilt.android.HiltAndroidApp
import com.yehor.finora.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import java.io.File
import javax.inject.Inject

@HiltAndroidApp
class FinoraApp : Application() {

    @Inject
    lateinit var rates: RateRepository

    @Inject
    lateinit var recurring: com.yehor.finora.data.repo.RecurringRepository

    @Inject
    lateinit var updates: com.yehor.finora.data.update.UpdateRepository

    @Inject
    @ApplicationScope
    lateinit var appScope: CoroutineScope

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        if (getProcessName() == base.packageName) {
            val dbFile = base.getDatabasePath(FinoraDatabase.FILE_NAME)
            val dbDir = dbFile.parentFile ?: File(base.applicationInfo.dataDir, "databases")
            PendingImportApplier.run(dbDir, base.cacheDir)
            CloudRestore.run(this)
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (getProcessName() == packageName) {
            rates.start(appScope)
            recurring.start(appScope)
            updates.start(appScope)
        }
    }
}
