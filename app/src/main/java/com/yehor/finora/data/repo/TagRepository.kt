package com.yehor.finora.data.repo

import androidx.room.withTransaction
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.TagEntity
import com.yehor.finora.domain.tag.Tag
import com.yehor.finora.domain.tag.TagNameRules
import com.yehor.finora.domain.tag.TagUsage
import com.yehor.finora.domain.tag.TagWithUsage
import com.yehor.finora.di.ApplicationScope
import com.yehor.finora.di.SHARED_FLOW_STOP_MS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import java.text.Collator
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TagRepository @Inject constructor(
    private val db: FinoraDatabase,
    @ApplicationScope appScope: CoroutineScope,
) {

    private val all: Flow<List<Tag>> =
        db.tagDao().observeAll().map { list ->
            list.map { Tag(it.id, it.name, it.color, it.createdAt) }
        }
            .distinctUntilChanged()
            .shareIn(appScope, SharingStarted.WhileSubscribed(SHARED_FLOW_STOP_MS), replay = 1)

    fun observeAll(): Flow<List<Tag>> = all

    private val allWithUsage: Flow<List<TagWithUsage>> =
        db.tagDao().observeAllWithUsage().map { rows ->
            val collator = Collator.getInstance(Locale.getDefault())
            rows.map { row ->
                TagWithUsage(
                    tag = Tag(
                        id = row.tag.id,
                        name = row.tag.name,
                        color = row.tag.color,
                        createdAt = row.tag.createdAt,
                    ),
                    usageCount = row.usageCount,
                )
            }.sortedWith { a, b -> collator.compare(a.tag.name, b.tag.name) }
        }
            .distinctUntilChanged()
            .shareIn(appScope, SharingStarted.WhileSubscribed(SHARED_FLOW_STOP_MS), replay = 1)

    fun observeAllWithUsage(): Flow<List<TagWithUsage>> = allWithUsage

    private val usage: Flow<List<TagUsage>> =
        db.tagDao().observeTagUsage().map { rows ->
            rows.map { TagUsage(it.tagId, it.categoryId, it.accountId, it.lastUsed) }
        }
            .distinctUntilChanged()
            .shareIn(appScope, SharingStarted.WhileSubscribed(SHARED_FLOW_STOP_MS), replay = 1)

    fun observeUsage(): Flow<List<TagUsage>> = usage

    suspend fun create(name: String, color: Long?, now: Long = System.currentTimeMillis()): Long =
        db.withTransaction {
            val error = TagNameRules.validate(name)
            if (error != null) throw InvalidTagNameException(error)
            val normalized = TagNameRules.normalize(name)
            val key = TagNameRules.key(normalized)

            val existing = db.tagDao().getAll()
            val duplicate = existing.find { TagNameRules.key(it.name) == key }
            if (duplicate != null) {
                throw DuplicateTagNameException(duplicate.id)
            }

            db.tagDao().insert(
                TagEntity(
                    name = normalized,
                    color = color,
                    createdAt = now,
                ),
            )
        }

    suspend fun rename(id: Long, name: String) = db.withTransaction {
        val error = TagNameRules.validate(name)
        if (error != null) throw InvalidTagNameException(error)
        val normalized = TagNameRules.normalize(name)
        val key = TagNameRules.key(normalized)

        val current = db.tagDao().getById(id)
            ?: throw InvariantViolationException("Unknown tag $id")

        val existing = db.tagDao().getAll()
        val duplicate = existing.find { it.id != id && TagNameRules.key(it.name) == key }
        if (duplicate != null) {
            throw DuplicateTagNameException(duplicate.id)
        }

        db.tagDao().updateDetails(id, normalized, current.color)
    }

    suspend fun setColor(id: Long, color: Long?) =
        db.tagDao().setColor(id, color)

    suspend fun delete(id: Long) =
        db.tagDao().deleteById(id)

    suspend fun usageCount(id: Long): Int =
        db.tagDao().usageCount(id)
}
