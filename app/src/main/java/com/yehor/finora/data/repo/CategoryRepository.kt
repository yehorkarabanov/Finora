package com.yehor.finora.data.repo

import androidx.room.withTransaction
import com.yehor.finora.data.db.CategoryEntity
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.settings.DefaultCategoryNames
import com.yehor.finora.di.ApplicationScope
import com.yehor.finora.di.SHARED_FLOW_STOP_MS
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryDirectTotal
import com.yehor.finora.domain.category.CategoryRules
import com.yehor.finora.domain.category.CategoryRules.ParentCheck
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.category.SiblingGroup
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.settings.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** What deleting a category will touch. [suggestedTarget] is the parent, or null for Uncategorized. */
data class DeletionImpact(
    val directOperationCount: Int,
    val childCount: Int,
    val suggestedTarget: Long?,
    val scheduleCount: Int = 0,
)

/** Where the direct operations of a deleted category go. */
sealed interface ReassignTarget {
    data class To(val categoryId: Long) : ReassignTarget
    data object Uncategorized : ReassignTarget
}

@Singleton
class CategoryRepository @Inject constructor(
    private val db: FinoraDatabase,
    @ApplicationScope private val appScope: CoroutineScope,
    private val defaultNames: DefaultCategoryNames,
) {

    private fun CategoryEntity.toDomain(lang: AppLanguage? = null) = Category(
        id = id,
        name = if (lang != null) defaultNames.display(name, seedKey, lang) else defaultNames.display(name, seedKey),
        icon = icon,
        color = color,
        type = type,
        parentId = parentId,
        createdAt = createdAt,
    )

    private val all: Flow<List<Category>> =
        combine(
            db.categoryDao().observeAll(),
            defaultNames.language
        ) { list, lang -> list.map { it.toDomain(lang) } }
            .distinctUntilChanged()
            .shareIn(appScope, SharingStarted.WhileSubscribed(SHARED_FLOW_STOP_MS), replay = 1)

    fun observeAll(): Flow<List<Category>> = all

    private suspend fun loadTree(): CategoryTree =
        CategoryTree(db.categoryDao().getAll().map { it.toDomain() })

    suspend fun create(
        name: String,
        type: CategoryType,
        parentId: Long?,
        icon: String?,
        color: Long?,
        now: Long = System.currentTimeMillis(),
    ): Long = db.withTransaction {
        val check = CategoryRules.checkParent(loadTree(), null, type, parentId)
        if (check != ParentCheck.OK) throw InvalidCategoryParentException(check)
        db.categoryDao().insert(
            CategoryEntity(
                name = name, icon = icon, color = color, type = type, parentId = parentId, createdAt = now,
                position = db.categoryDao().nextPosition(type, parentId),
            ),
        )
    }

    suspend fun update(id: Long, name: String, icon: String?, color: Long?) {
        // An untouched localized default name must not be frozen into the database in the current language.
        // A changed name is the user's own text: it drops the seed key and is never translated again.
        val entity = db.categoryDao().getById(id)
        if (entity != null && defaultNames.display(entity.name, entity.seedKey) == name) {
            db.categoryDao().updateDetails(id, entity.name, entity.seedKey, icon, color)
        } else {
            db.categoryDao().updateDetails(id, name, null, icon, color)
        }
    }

    suspend fun move(id: Long, newParentId: Long?) = db.withTransaction {
        val entity = db.categoryDao().getById(id)
            ?: throw InvariantViolationException("Unknown category $id")
        val check = CategoryRules.checkParent(loadTree(), id, entity.type, newParentId)
        if (check != ParentCheck.OK) throw InvalidCategoryParentException(check)
        db.categoryDao().setParentAt(id, newParentId, db.categoryDao().nextPosition(entity.type, newParentId))
    }

    /** Saves the user's sibling order in the application scope, so leaving the screen cannot cancel it. */
    fun saveOrder(groups: Map<SiblingGroup, List<Long>>): Job =
        appScope.launch { db.categoryDao().updatePositions(groups) }

    suspend fun deletionImpact(id: Long): DeletionImpact {
        val entity = db.categoryDao().getById(id)
            ?: throw InvariantViolationException("Unknown category $id")
        return DeletionImpact(
            directOperationCount = db.categoryDao().operationCount(id),
            childCount = db.categoryDao().childCount(id),
            suggestedTarget = entity.parentId,
            scheduleCount = db.recurringDao().scheduleCountForCategory(id),
        )
    }

    /**
     * Rules C6 to C10: reassign the direct operations, move immediate subcategories up to the deleted
     * category's parent, delete the row. One transaction; any failure rolls all of it back.
     */
    suspend fun delete(
        id: Long,
        target: ReassignTarget,
        now: Long = System.currentTimeMillis(),
    ) = db.withTransaction {
        val entity = db.categoryDao().getById(id)
            ?: throw InvariantViolationException("Unknown category $id")
        val targetId: Long? = when (target) {
            ReassignTarget.Uncategorized -> null
            is ReassignTarget.To -> {
                if (target.categoryId == id) {
                    throw InvariantViolationException("Cannot reassign operations to the category being deleted")
                }
                val targetEntity = db.categoryDao().getById(target.categoryId)
                    ?: throw InvariantViolationException("Unknown target category ${target.categoryId}")
                if (targetEntity.type != entity.type) {
                    throw InvariantViolationException("Target category has a different type")
                }
                target.categoryId
            }
        }
        db.recurringDao().reassignCategory(id, targetId)
        db.categoryDao().reassignOperations(id, targetId, now)
        db.eventDao().reassignCategory(id, targetId)
        val base = db.categoryDao().nextPosition(entity.type, entity.parentId)
        db.categoryDao().childrenOf(id).forEachIndexed { i, child ->
            db.categoryDao().setParentAt(child.id, entity.parentId, base + i)
        }
        db.categoryDao().deleteById(id)
    }

    /** Direct (not rolled-up) totals; [type] must be INCOME or EXPENSE. */
    suspend fun directTotals(
        type: OperationType,
        from: Long = Long.MIN_VALUE,
        to: Long = Long.MAX_VALUE,
    ): List<CategoryDirectTotal> {
        require(type == OperationType.INCOME || type == OperationType.EXPENSE) {
            "directTotals supports INCOME and EXPENSE only"
        }
        return db.categoryDao().directTotals(type, from, to).map {
            CategoryDirectTotal(it.categoryId, it.currencyCode, it.totalMinor, it.operationCount)
        }
    }
}
