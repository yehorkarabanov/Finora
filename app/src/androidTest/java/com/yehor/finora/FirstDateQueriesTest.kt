package com.yehor.finora

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.AccountEntity
import com.yehor.finora.data.db.CategoryEntity
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.FinoraDatabaseCallback
import com.yehor.finora.data.repo.EntryDraft
import com.yehor.finora.data.repo.OperationRepository
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class FirstDateQueriesTest {

    private lateinit var db: FinoraDatabase
    private lateinit var repo: OperationRepository

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, FinoraDatabase::class.java)
            .addCallback(FinoraDatabaseCallback)
            .build()
        repo = OperationRepository(db)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun account(code: String = "USD"): Long =
        db.accountDao().insert(
            AccountEntity(
                name = "Account $code", currencyCode = code, type = "CASH", icon = null, color = null,
                description = null, status = AccountStatus.ACTIVE, createdAt = 0,
            ),
        )

    private suspend fun category(type: CategoryType = CategoryType.EXPENSE): Long =
        db.categoryDao().insert(
            CategoryEntity(
                name = "c", icon = null, color = null, type = type, parentId = null, createdAt = 0,
            ),
        )

    private suspend fun expense(accId: Long, at: Long, catId: Long): Long =
        repo.insertOperation(
            type = OperationType.EXPENSE,
            occurredAt = at,
            entries = listOf(EntryDraft(accId, -100L)),
            categoryId = catId,
        )

    private suspend fun global() = db.operationDao().observeEarliestOccurredAt().first()
    private suspend fun forAccount(id: Long) = db.ledgerEntryDao().observeEarliestOccurredAt(id).first()

    @Test fun globalEmptyIsNull() = runBlocking { assertNull(global()) }

    @Test fun globalOpeningBalanceOnly() = runBlocking {
        val a = account()
        repo.setOpeningBalance(a, 1000L, 500L)
        assertEquals(500L, global())
    }

    @Test fun globalMixedTakesMinimum() = runBlocking {
        val a = account()
        val b = account("EUR")
        val cat = category()
        repo.setOpeningBalance(a, 1000L, 500L)
        expense(a, 2000L, cat)
        expense(b, 300L, cat)
        assertEquals(300L, global())
    }

    @Test fun emptyAfterDeleteIsNull() = runBlocking {
        val a = account()
        val id = expense(a, 1000L, category())
        assertEquals(1000L, global())
        repo.deleteOperation(id)
        assertNull(global())
    }

    @Test fun accountEmptyIsNull() = runBlocking {
        val a = account()
        val b = account("EUR")
        expense(a, 1000L, category())
        assertNull(forAccount(b))
    }

    @Test fun accountOpeningBalanceOnly() = runBlocking {
        val a = account()
        repo.setOpeningBalance(a, 1000L, 500L)
        assertEquals(500L, forAccount(a))
    }

    @Test fun accountMixedIgnoresOtherAccounts() = runBlocking {
        val a = account()
        val b = account("EUR")
        val cat = category()
        repo.setOpeningBalance(a, 1000L, 500L)
        expense(a, 2000L, cat)
        expense(b, 100L, cat)
        assertEquals(500L, forAccount(a))
        assertEquals(100L, forAccount(b))
    }
}
