package com.yehor.finora

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.CategoryEntity
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.FinoraDatabaseCallback
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.settings.AppLocaleController
import com.yehor.finora.data.settings.DefaultCategoryNames
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.settings.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class DefaultCategoryNamesTest {

    private lateinit var db: FinoraDatabase
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var controller: AppLocaleController
    private lateinit var names: DefaultCategoryNames
    private lateinit var repo: CategoryRepository

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        controller = AppLocaleController(context)
        names = testDefaultCategoryNames(controller)
        db = Room.inMemoryDatabaseBuilder(context, FinoraDatabase::class.java)
            .addCallback(FinoraDatabaseCallback)
            .build()
        repo = CategoryRepository(db, appScope, names)
    }

    @After
    fun tearDown() {
        controller.setLanguage(AppLanguage.SYSTEM)
        appScope.cancelAndJoinBlocking()
        db.close()
    }

    @Test
    fun translatesByKey() {
        assertEquals("Food", names.display("Food", "food", AppLanguage.ENGLISH))
        assertNotEquals("Food", names.display("Food", "food", AppLanguage.RUSSIAN))
        assertEquals("Їжа", names.display("Food", "food", AppLanguage.UKRAINIAN))
    }

    @Test
    fun userNameMatchingSeedIsNotTranslated() {
        assertEquals("Taxi", names.display("Taxi", null, AppLanguage.RUSSIAN))
    }

    @Test
    fun unknownKeyFallsBackToName() {
        assertEquals("X", names.display("X", "no_such_key", AppLanguage.RUSSIAN))
    }

    @Test
    fun createdCategoryHasNoKey() = runBlocking {
        val id = repo.create("Taxi", CategoryType.EXPENSE, null, null, null)
        val entity = db.categoryDao().getById(id)
        assertNull(entity?.seedKey)
    }

    @Test
    fun iconOnlyEditKeepsKey() = runBlocking {
        val id = db.categoryDao().insert(
            CategoryEntity(
                name = "Food",
                seedKey = "food",
                type = CategoryType.EXPENSE,
                parentId = null,
                icon = "restaurant",
                color = 0xFFEA6A0CL,
                createdAt = System.currentTimeMillis(),
            ),
        )
        controller.setLanguage(AppLanguage.RUSSIAN)
        repo.update(id, names.display("Food", "food"), "groceries", null)
        val entity = db.categoryDao().getById(id)
        assertEquals("Food", entity?.name)
        assertEquals("food", entity?.seedKey)
        assertEquals("groceries", entity?.icon)
    }

    @Test
    fun renameClearsKey() = runBlocking {
        val id = db.categoryDao().insert(
            CategoryEntity(
                name = "Food",
                seedKey = "food",
                type = CategoryType.EXPENSE,
                parentId = null,
                icon = "restaurant",
                color = 0xFFEA6A0CL,
                createdAt = System.currentTimeMillis(),
            ),
        )
        repo.update(id, "Dining", null, null)
        val entity = db.categoryDao().getById(id)
        assertEquals("Dining", entity?.name)
        assertNull(entity?.seedKey)
    }

    @Test
    fun renameToEnglishNameStaysAsTyped() = runBlocking {
        val id = db.categoryDao().insert(
            CategoryEntity(
                name = "Food",
                seedKey = "food",
                type = CategoryType.EXPENSE,
                parentId = null,
                icon = "restaurant",
                color = 0xFFEA6A0CL,
                createdAt = System.currentTimeMillis(),
            ),
        )
        controller.setLanguage(AppLanguage.RUSSIAN)
        repo.update(id, "Food", null, null)
        val entity = db.categoryDao().getById(id)
        assertEquals("Food", entity?.name)
        assertNull(entity?.seedKey)
        val domain = repo.observeAll().first().single { it.id == id }
        assertEquals("Food", domain.name)
    }
}
