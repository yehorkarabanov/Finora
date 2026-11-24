package com.yehor.finora

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.FinoraDatabaseCallback
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.settings.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test

class DefaultCategoryNamesTest {

    private lateinit var db: FinoraDatabase
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val names = testDefaultCategoryNames()
    private lateinit var repo: CategoryRepository

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, FinoraDatabase::class.java)
            .addCallback(FinoraDatabaseCallback)
            .build()
        repo = CategoryRepository(db, appScope, names)
    }

    @After
    fun tearDown() {
        appScope.cancel()
        db.close()
    }

    @Test
    fun seededEnglishNameMapsToRussian() {
        assertEquals("Food", names.display("Food", AppLanguage.ENGLISH))
        assertNotEquals("Food", names.display("Food", AppLanguage.RUSSIAN))
    }

    @Test
    fun customNameIsNeverTranslated() {
        assertEquals("My own thing", names.display("My own thing", AppLanguage.RUSSIAN))
    }

    @Test
    fun savingTranslatedNameKeepsStoredEnglish() = runBlocking {
        val id = repo.create("Food", CategoryType.EXPENSE, null, null, null)
        repo.update(id, names.display("Food"), null, null)
        assertEquals("Food", db.categoryDao().getById(id)?.name)
    }

    @Test
    fun savingOtherTextStoresIt() = runBlocking {
        val id = repo.create("Food", CategoryType.EXPENSE, null, null, null)
        repo.update(id, "Dining", null, null)
        assertEquals("Dining", db.categoryDao().getById(id)?.name)
    }
}
