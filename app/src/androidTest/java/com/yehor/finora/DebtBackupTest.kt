package com.yehor.finora

import android.net.Uri
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.dataio.BackupExporter
import com.yehor.finora.data.db.AppSettingEntity
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.FinoraDatabaseCallback
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.OperationRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.domain.account.AccountGroup
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.model.StyleId
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/** A backup is a copy of the database: the account types, the order of the groups, the total's setting and the style are in it. */
class DebtBackupTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val file = File(context.cacheDir, "debt-backup-test.db")
    private val open = mutableListOf<FinoraDatabase>()

    @After
    fun tearDown() {
        appScope.cancelAndJoinBlocking()
        open.forEach { it.close() }
        listOf("", "-wal", "-shm").forEach { File(file.path + it).delete() }
    }

    @Test
    fun backupKeepsTypesGroupOrderAndTheSettings() = runBlocking {
        val source = Room.inMemoryDatabaseBuilder(context, FinoraDatabase::class.java)
            .addCallback(FinoraDatabaseCallback).build().also { open += it }
        AccountRepository(source, OperationRepository(source), appScope)
            .create("Denys", "PLN", "DEBT", "person", null, null, null, null)
        source.appSettingDao().upsert(AppSettingEntity(AccountRepository.KEY_GROUP_ORDER, "DEBTS,ACCOUNTS", 0))
        SettingsRepository(source.appSettingDao(), source.accountDao(), appScope, context)
            .run {
                setTotalTypes(setOf(AccountType.BANK, AccountType.DEBT))
                setStyle(StyleId.NOTHING)
            }

        BackupExporter(context, source).export(Uri.fromFile(file.apply { createNewFile() }))

        val restored = Room.databaseBuilder(context, FinoraDatabase::class.java, file.path)
            .addCallback(FinoraDatabaseCallback).build().also { open += it }
        val accounts = AccountRepository(restored, OperationRepository(restored), appScope)
        assertEquals(AccountType.DEBT, accounts.getAccounts().single().type)
        assertEquals(listOf(AccountGroup.DEBTS, AccountGroup.ACCOUNTS), accounts.observeGroupOrder().first())
        val settings = SettingsRepository(restored.appSettingDao(), restored.accountDao(), appScope, context)
        assertEquals(setOf(AccountType.BANK, AccountType.DEBT), settings.totalTypes.first())
        assertEquals(StyleId.NOTHING, settings.style.first())
    }
}
