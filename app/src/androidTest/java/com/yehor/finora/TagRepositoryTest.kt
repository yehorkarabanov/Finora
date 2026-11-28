package com.yehor.finora

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.db.AccountEntity
import com.yehor.finora.data.db.CategoryEntity
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.FinoraDatabaseCallback
import com.yehor.finora.data.db.InvariantChecker
import com.yehor.finora.data.repo.DuplicateTagNameException
import com.yehor.finora.data.repo.EntryDraft
import com.yehor.finora.data.repo.InvalidTagNameException
import com.yehor.finora.data.repo.OperationRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.operation.TransferDraft
import com.yehor.finora.domain.tag.TagUsage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class TagRepositoryTest {

    private lateinit var db: FinoraDatabase
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var tagRepo: TagRepository
    private lateinit var opRepo: OperationRepository

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, FinoraDatabase::class.java)
            .addCallback(FinoraDatabaseCallback)
            .build()
        tagRepo = TagRepository(db, appScope)
        opRepo = OperationRepository(db)
    }

    @After
    fun tearDown() {
        appScope.cancel()
        db.close()
    }

    private inline fun <reified T : Throwable> assertFails(block: () -> Unit) {
        try {
            block()
        } catch (e: Throwable) {
            if (e is T) return
            throw e
        }
        fail("expected ${T::class.simpleName}")
    }

    @Test
    fun createAndDuplicateCaseInsensitive() = runBlocking {
        val id1 = tagRepo.create("Debt", 0xFF0000L)
        assertTrue(id1 > 0)

        assertFails<DuplicateTagNameException> {
            runBlocking { tagRepo.create("debt", null) }
        }
        assertFails<DuplicateTagNameException> {
            runBlocking { tagRepo.create("  DEBT  ", null) }
        }
        assertFails<InvalidTagNameException> {
            runBlocking { tagRepo.create("", null) }
        }
    }

    @Test
    fun renameAndRecolorDoesNotTouchOperationUpdatedAt() = runBlocking {
        val accId = db.accountDao().insert(
            AccountEntity(name = "A", currencyCode = "USD", type = "CASH", icon = null, color = null, description = null, status = AccountStatus.ACTIVE, createdAt = 0L)
        )
        val tagId = tagRepo.create("Food", null)
        val opId = opRepo.insertOperation(
            type = OperationType.EXPENSE,
            occurredAt = 1000L,
            entries = listOf(EntryDraft(accId, -100L)),
            tagIds = setOf(tagId),
            now = 5000L,
        )

        val beforeOp = db.operationDao().getById(opId)!!
        assertEquals(5000L, beforeOp.updatedAt)

        // Rename tag
        tagRepo.rename(tagId, "Food & Drinks")
        tagRepo.setColor(tagId, 0x00FF00L)

        val afterOp = db.operationDao().getById(opId)!!
        assertEquals(5000L, afterOp.updatedAt) // untouched!

        val list = tagRepo.observeAllWithUsage().first()
        assertEquals(1, list.size)
        assertEquals("Food & Drinks", list.first().tag.name)
        assertEquals(1, list.first().usageCount)
    }

    @Test
    fun deleteTagRemovesLinksKeepsOperation() = runBlocking {
        val accId = db.accountDao().insert(
            AccountEntity(name = "A", currencyCode = "USD", type = "CASH", icon = null, color = null, description = null, status = AccountStatus.ACTIVE, createdAt = 0L)
        )
        val tagId = tagRepo.create("Travel", null)
        val opId = opRepo.insertOperation(
            type = OperationType.EXPENSE,
            occurredAt = 1000L,
            entries = listOf(EntryDraft(accId, -100L)),
            tagIds = setOf(tagId),
        )

        tagRepo.delete(tagId)

        val op = db.operationDao().getById(opId)
        assertTrue(op != null)
        val tags = db.operationTagDao().tagIdsOf(opId)
        assertTrue(tags.isEmpty())
        assertTrue(InvariantChecker.check(db.openHelper.writableDatabase).isEmpty())
    }

    private suspend fun account(name: String): Long = db.accountDao().insert(
        AccountEntity(name = name, currencyCode = "USD", type = "CASH", icon = null, color = null, description = null, status = AccountStatus.ACTIVE, createdAt = 0L)
    )

    @Test
    fun usageGroupsByCategoryAndAccountWithLatestTime() = runBlocking {
        val acc = account("A")
        val cat = db.categoryDao().insert(
            CategoryEntity(name = "Food", icon = null, color = null, type = CategoryType.EXPENSE, parentId = null, createdAt = 0L)
        )
        val tag = tagRepo.create("T", null)
        for (at in listOf(100L, 200L)) {
            opRepo.insertOperation(
                type = OperationType.EXPENSE,
                occurredAt = at,
                entries = listOf(EntryDraft(acc, -100L)),
                categoryId = cat,
                tagIds = setOf(tag),
                now = 1000L,
            )
        }

        assertEquals(listOf(TagUsage(tag, cat, acc, 200L)), tagRepo.observeUsage().first())
    }

    @Test
    fun transferYieldsOneRowPerAccount() = runBlocking {
        val a = account("A")
        val b = account("B")
        val tag = tagRepo.create("T", null)
        opRepo.insertTransfer(
            TransferDraft(
                sourceAccountId = a,
                destAccountId = b,
                sentAmountMinor = 100L,
                receivedAmountMinor = 100L,
                categoryId = null,
                occurredAt = 300L,
                description = null,
                tagIds = setOf(tag),
            ),
            now = 1000L,
        )

        val rows = tagRepo.observeUsage().first().toSet()
        // The draft's category is stored as-is: null here.
        assertEquals(setOf(TagUsage(tag, null, a, 300L), TagUsage(tag, null, b, 300L)), rows)
    }

    @Test
    fun untaggedOperationsYieldNothing() = runBlocking {
        val acc = account("A")
        opRepo.insertOperation(
            type = OperationType.EXPENSE,
            occurredAt = 100L,
            entries = listOf(EntryDraft(acc, -100L)),
            now = 1000L,
        )

        assertTrue(tagRepo.observeUsage().first().isEmpty())
    }
}
