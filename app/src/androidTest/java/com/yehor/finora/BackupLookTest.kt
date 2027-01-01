package com.yehor.finora

import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.dataio.BackupExporter
import com.yehor.finora.data.dataio.BackupImporter
import com.yehor.finora.data.dataio.PendingImportApplier
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.domain.dataio.StagingResult
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.model.ThemeMode
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a restored backup does to the theme and the style. */
class BackupLookTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val fixture = SplitFixture()
    private val file = File(context.cacheDir, "backup-look-test").apply { createNewFile() }
    private val databases = context.getDatabasePath(FinoraDatabase.FILE_NAME).parentFile

    @After
    fun tearDown() {
        fixture.close()
        file.delete()
        listOf("", "-wal", "-shm").forEach { File(databases, PendingImportApplier.STAGING_DB_NAME + it).delete() }
    }

    private suspend fun export() = BackupExporter(context, fixture.db).export(Uri.fromFile(file))

    /** The settings of the database that would take the place of the one in the app. */
    private suspend fun restored(): Map<String, String> {
        val result = BackupImporter(context, fixture.db).stage(Uri.fromFile(file))
        assertTrue(result.toString(), result is StagingResult.Ready)
        val staged = File(databases, PendingImportApplier.STAGING_DB_NAME)
        assertEquals((result as StagingResult.Ready).sha256, PendingImportApplier.computeSha256(staged))
        return SQLiteDatabase.openDatabase(staged.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT `key`, value FROM app_setting", null).use { c -> buildMap { while (c.moveToNext()) put(c.getString(0), c.getString(1)) } }
        }
    }

    @Test
    fun theLookOfThisPhoneStaysAndTheRestComesFromTheFile() = runBlocking {
        fixture.settings.setThemeMode(ThemeMode.LIGHT)
        fixture.settings.setDisplayCurrency("EUR")
        export()
        fixture.settings.setThemeMode(ThemeMode.DARK)
        fixture.settings.setStyle(StyleId.NOTHING)
        fixture.settings.setDisplayCurrency("USD")
        val settings = restored()
        assertEquals("dark", settings[SettingsRepository.KEY_THEME_MODE])
        assertEquals("nothing", settings[SettingsRepository.KEY_STYLE])
        assertEquals("EUR", settings[SettingsRepository.KEY_DISPLAY_CURRENCY])
    }

    @Test
    fun aPhoneWithoutAChoiceTakesTheLookOfTheFile() = runBlocking {
        fixture.settings.setThemeMode(ThemeMode.DARK)
        fixture.settings.setStyle(StyleId.NOTHING)
        export()
        fixture.db.appSettingDao().delete(SettingsRepository.KEY_THEME_MODE)
        fixture.db.appSettingDao().delete(SettingsRepository.KEY_STYLE)
        val settings = restored()
        assertEquals("dark", settings[SettingsRepository.KEY_THEME_MODE])
        assertEquals("nothing", settings[SettingsRepository.KEY_STYLE])
    }
}
