package com.godrill.app.data.repository

import androidx.room.withTransaction
import com.godrill.app.core.database.GoDrillDatabase
import com.godrill.app.core.database.entity.FavoriteEntity
import com.godrill.app.core.database.entity.NoteEntity
import com.godrill.app.core.database.entity.QuestionTagEntity
import com.godrill.app.core.database.entity.TagEntity
import com.godrill.app.core.time.LogicalDayProvider
import com.godrill.app.data.mapper.toDomain
import com.godrill.app.data.mapper.toEntity
import com.godrill.app.data.seed.SeedLoader
import com.godrill.app.domain.model.Category
import com.godrill.app.domain.model.DataSource
import com.godrill.app.domain.model.Question
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class QuestionRepository @Inject constructor(
    private val db: GoDrillDatabase,
    private val seedLoader: SeedLoader,
    private val logicalDayProvider: LogicalDayProvider,
    private val json: Json,
) {
    companion object {
        const val PENDING_REVIEW = "PENDING_REVIEW"
    }
    private val categoryDao = db.categoryDao()
    private val questionDao = db.questionDao()
    private val tagDao = db.tagDao()
    private val favoriteDao = db.favoriteDao()
    private val noteDao = db.noteDao()
    private val wrongBookDao = db.wrongBookDao()

    fun observeCategories(): Flow<List<Category>> =
        categoryDao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun getAllCategories(): List<Category> =
        categoryDao.getAll().map { it.toDomain() }

    fun observeVisibleQuestions(): Flow<List<Question>> =
        questionDao.observeVisible().map { list -> list.map { it.toDomain(json) } }

    fun observeHiddenQuestions(): Flow<List<Question>> =
        questionDao.observeHidden().map { list -> list.map { it.toDomain(json) } }

    fun observeQuestion(id: String): Flow<Question?> =
        questionDao.observeById(id).map { entity ->
            entity?.let { it.toDomain(json, tagDao.getTagNamesForQuestion(it.id)) }
        }

    suspend fun getQuestion(id: String): Question? {
        val entity = questionDao.getById(id) ?: return null
        val tags = tagDao.getTagNamesForQuestion(id)
        return entity.toDomain(json, tags)
    }

    suspend fun getVisibleQuestionsByIds(ids: List<String>): List<Question> {
        if (ids.isEmpty()) return emptyList()
        val map = questionDao.getVisibleByIds(ids).associateBy { it.id }
        return ids.mapNotNull { id ->
            map[id]?.let { it.toDomain(json, tagDao.getTagNamesForQuestion(it.id)) }
        }
    }

    suspend fun searchQuestions(keyword: String): List<Question> {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) return emptyList()
        return questionDao.search(trimmed).map { it.toDomain(json, tagDao.getTagNamesForQuestion(it.id)) }
    }

    suspend fun saveQuestion(question: Question) {
        val now = logicalDayProvider.nowMillis()
        db.withTransaction {
            val existing = questionDao.getById(question.id)
            val entity = if (existing == null) {
                question.copy(createdAt = now, updatedAt = now).toEntity(json)
            } else {
                val markModified = existing.source == DataSource.BUILTIN.name || existing.isModified == 1
                question.copy(
                    source = DataSource.valueOf(existing.source),
                    isModified = markModified,
                    isHidden = existing.isHidden == 1,
                    reviewStatus = existing.reviewStatus,
                    createdAt = existing.createdAt,
                    updatedAt = now,
                ).toEntity(json)
            }
            questionDao.upsert(entity)
            replaceTags(question.id, question.tags)
        }
    }

    /** AI 出题草稿入库：source=AI、review_status=PENDING_REVIEW，不进入练习/搜索/统计 */
    suspend fun saveAIDraft(question: Question) {
        val now = logicalDayProvider.nowMillis()
        db.withTransaction {
            questionDao.upsert(
                question.copy(
                    source = DataSource.AI,
                    reviewStatus = PENDING_REVIEW,
                    createdAt = now,
                    updatedAt = now,
                ).toEntity(json),
            )
            replaceTags(question.id, question.tags)
        }
    }

    /** 采纳待审核题目：进入正式题库 */
    suspend fun approveReviewQuestion(questionId: String) {
        questionDao.clearReviewStatus(questionId, logicalDayProvider.nowMillis())
    }

    fun observePendingReview(): Flow<List<Question>> =
        questionDao.observePendingReview().map { list -> list.map { it.toDomain(json) } }

    suspend fun restoreHiddenQuestion(questionId: String) {
        questionDao.setHidden(questionId, 0, logicalDayProvider.nowMillis())
    }

    suspend fun createCategory(parentId: String?, name: String, sortOrder: Int): Category {
        val category = Category(
            id = UUID.randomUUID().toString(),
            parentId = parentId,
            name = name.trim(),
            sortOrder = sortOrder,
            source = DataSource.USER,
            isModified = false,
        )
        categoryDao.upsert(category.toEntity())
        return category
    }

    suspend fun updateCategory(categoryId: String, name: String, sortOrder: Int) {
        val existing = categoryDao.getById(categoryId) ?: return
        val isModified = if (existing.source == DataSource.BUILTIN.name) 1 else existing.isModified
        categoryDao.upsert(
            existing.copy(
                name = name.trim(),
                sortOrder = sortOrder,
                isModified = isModified,
            ),
        )
    }

    suspend fun restoreDefaultCategory(categoryId: String): Boolean {
        val seed = seedLoader.findSeedCategory(categoryId) ?: return false
        val existing = categoryDao.getById(categoryId) ?: return false
        categoryDao.upsert(
            existing.copy(
                parentId = seed.parentId,
                name = seed.name,
                sortOrder = seed.sortOrder,
                isModified = 0,
            ),
        )
        return true
    }

    suspend fun deleteCategory(categoryId: String): Result<Unit> {
        val count = questionDao.countByCategory(categoryId)
        if (count > 0) {
            return Result.failure(IllegalStateException("该分类下仍有 $count 道题目，请先迁移或删除题目"))
        }
        val children = categoryDao.getAll().filter { it.parentId == categoryId }
        if (children.isNotEmpty()) {
            return Result.failure(IllegalStateException("该分类下仍有子分类，请先删除子分类"))
        }
        categoryDao.deleteById(categoryId)
        return Result.success(Unit)
    }

    fun observeIsFavorite(questionId: String): Flow<Boolean> = favoriteDao.observeIsFavorite(questionId)

    fun observeFavorites() = favoriteDao.observeVisible()

    suspend fun toggleFavorite(questionId: String): Boolean {
        return if (favoriteDao.isFavorite(questionId)) {
            favoriteDao.deleteByQuestion(questionId)
            false
        } else {
            favoriteDao.upsert(FavoriteEntity(questionId, logicalDayProvider.nowMillis()))
            true
        }
    }

    fun observeNote(questionId: String): Flow<NoteEntity?> = noteDao.observeByQuestion(questionId)

    fun observeAllNotes(): Flow<List<NoteEntity>> = noteDao.observeVisible()

    suspend fun saveNote(questionId: String, content: String) {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) {
            noteDao.deleteByQuestion(questionId)
        } else {
            noteDao.upsert(NoteEntity(questionId, trimmed, logicalDayProvider.nowMillis()))
        }
    }

    fun observeWrongBook() = wrongBookDao.observeVisible()

    suspend fun removeFromWrongBook(questionId: String) {
        wrongBookDao.deleteByQuestion(questionId)
    }

    private suspend fun replaceTags(questionId: String, tags: List<String>) {
        tagDao.deleteLinksForQuestion(questionId)
        val links = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().map { name ->
            val existing = tagDao.findByName(name)
            val tagId = existing?.id ?: tagDao.insertTag(TagEntity(name = name)).let { inserted ->
                if (inserted > 0) inserted else tagDao.findByName(name)!!.id
            }
            QuestionTagEntity(questionId = questionId, tagId = tagId)
        }
        if (links.isNotEmpty()) {
            tagDao.insertQuestionTags(links)
        }
    }
}
