package com.yehor.finora

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.FinoraDatabaseCallback
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.TotalTypes
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.model.ThemeMode
import com.yehor.finora.data.db.AccountEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SettingsRepositoryTest {

    private lateinit var db: FinoraDatabase
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var repo: SettingsRepository

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, FinoraDatabase::class.java)
            .addCallback(FinoraDatabaseCallback)
            .build()
        repo = SettingsRepository(db.appSettingDao(), db.accountDao(), appScope, context)
    }

    @After
    fun tearDown() {
        appScope.cancelAndJoinBlocking()
        db.close()
    }

    @Test
    fun themeDefaultsToSystemAndRoundTrips() = runBlocking {
        assertEquals(ThemeMode.SYSTEM, repo.themeMode.first())
        repo.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, repo.themeMode.first())
        assertEquals("dark", db.appSettingDao().get("theme_mode"))
        repo.setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, repo.themeMode.first())
    }

    @Test
    fun theStyleIsKeptApartFromTheTheme() = runBlocking {
        assertEquals(StyleId.FINORA, repo.style.first())
        repo.setThemeMode(ThemeMode.DARK)
        repo.setStyle(StyleId.NOTHING)
        assertEquals(StyleId.NOTHING, repo.style.first())
        assertEquals(ThemeMode.DARK, repo.themeMode.first())
        assertEquals("nothing", db.appSettingDao().get("app_style"))
        repo.setStyle(StyleId.FINORA)
        assertEquals(StyleId.FINORA, repo.style.first())
    }

    @Test
    fun resolvedDisplayCurrencyIsNeverStored() = runBlocking {
        val resolved = repo.displayCurrency.first()
        assertTrue(resolved.isAutomatic)
        assertNull(db.appSettingDao().get("display_currency"))

        db.accountDao().insert(
            AccountEntity(
                name = "a", currencyCode = "PLN", type = "CASH", icon = null, color = null,
                description = null, status = AccountStatus.ACTIVE, createdAt = 0,
            ),
        )
        // The shared flow follows the insert asynchronously.
        val fromAccount = withTimeout(5_000) { repo.displayCurrency.first { it.currency.code == "PLN" } }
        assertEquals("PLN", fromAccount.currency.code)
        assertTrue(fromAccount.isAutomatic)
        assertNull(db.appSettingDao().get("display_currency"))
    }

    @Test
    fun anAutomaticCurrencyIgnoresAnOlderDebt() = runBlocking {
        fun account(code: String, type: String) = AccountEntity(
            name = "a", currencyCode = code, type = type, icon = null, color = null,
            description = null, status = AccountStatus.ACTIVE, createdAt = 0,
        )
        db.accountDao().insert(account("EUR", "DEBT"))
        db.accountDao().insert(account("PLN", "CASH"))
        assertEquals("PLN", withTimeout(5_000) { repo.displayCurrency.first { it.currency.code != "EUR" && it.currency.code != "USD" } }.currency.code)
    }

    @Test
    fun totalTypesRoundTrip() = runBlocking {
        assertEquals(TotalTypes.DEFAULT, repo.totalTypes.first())
        repo.setTotalTypes(setOf(AccountType.BANK, AccountType.DEBT))
        assertEquals(setOf(AccountType.BANK, AccountType.DEBT), repo.totalTypes.first())
        assertEquals("BANK,DEBT", db.appSettingDao().get("total_account_types"))
    }

    @Test
    fun explicitDisplayCurrencyWinsAndIsStored() = runBlocking {
        repo.setDisplayCurrency("JPY")
        val resolved = repo.displayCurrency.first()
        assertEquals("JPY", resolved.currency.code)
        assertFalse(resolved.isAutomatic)
        assertEquals("JPY", db.appSettingDao().get("display_currency"))
    }
}
