package com.godrill.app.data.bank

import androidx.room.withTransaction
import com.godrill.app.core.database.GoDrillDatabase
import com.godrill.app.core.database.entity.QuestionTagEntity
import com.godrill.app.core.database.entity.TagEntity
import com.godrill.app.core.time.LogicalDayProvider
import com.godrill.app.data.mapper.toDomain
import com.godrill.app.data.mapper.toEntity
import com.godrill.app.domain.model.DataSource
import com.godrill.app.domain.validator.QuestionValidator
import com.godrill.app.domain.validator.ValidationError
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

enum class ImportConflictPolicy { SKIP_ALL, OVERWRITE_ALL }

enum class ExportScope { ALL, USER_ONLY, BY_CATEGORY }

data class ImportPreview(
    val bank: QuestionBankDto,
    val newCount: Int,
    val conflictCount: Int,
    val errors: List<ValidationError>,
)

@Singleton
class BankImportExportManager @Inject constructor(
    private val db: GoDrillDatabase,
    private val validator: QuestionValidator,
    private val logicalDayProvider: LogicalDayProvider,
    private val json: Json,
) {
    suspend fun previewImport(rawJson: String): Result<ImportPreview> {
        val bank = runCatching { json.decodeFromString<QuestionBankDto>(rawJson) }
            .getOrElse { return Result.failure(IllegalArgumentException("JSON 解析失败：${it.message}")) }

        if (bank.schemaVersion != 1) {
            return Result.failure(IllegalArgumentException("不支持的题库 Schema 版本：${bank.schemaVersion}"))
        }

        val now = logicalDayProvider.nowMillis()
        val existingCatIds = db.categoryDao().getAll().map { it.id }.toSet()
        val fileCatIds = bank.categories.map { it.id }.toSet()
        val knownCatIds = existingCatIds + fileCatIds
        val existingQIds = db.questionDao().getAll().map { it.id }.toSet()

        val questions = runCatching { bank.questions.map { it.toDomain(DataSource.USER, now) } }
            .getOrElse { return Result.failure(IllegalArgumentException("题目字段格式非法：${it.message}")) }

        // 父分类必须存在（文件内或数据库中），拒绝导入“孤儿分类”导致的题目不可达
        val parentErrors = bank.categories
            .filter { c -> !c.parentId.isNullOrBlank() && c.parentId !in knownCatIds }
            .map { ValidationError(it.id, "S9", "父分类 '${it.parentId}' 不存在（既不在文件中也不在数据库中）") }

        val errors = parentErrors + validator.validateBatch(
            categoryIdsInFile = bank.categories.map { it.id },
            existingCategoryIdsInDb = existingCatIds,
            questions = questions,
        )

        val conflicts = questions.count { it.id in existingQIds }
        val newCount = questions.size - conflicts
        return Result.success(ImportPreview(bank, newCount, conflicts, errors))
    }

    suspend fun applyImport(bank: QuestionBankDto, policy: ImportConflictPolicy): Int {
        val now = logicalDayProvider.nowMillis()
        var imported = 0
        db.withTransaction {
            val categoryDao = db.categoryDao()
            val questionDao = db.questionDao()
            val tagDao = db.tagDao()

            for (c in bank.categories) {
                if (categoryDao.getById(c.id) == null) {
                    categoryDao.upsert(c.toDomain(DataSource.USER).toEntity())
                }
            }

            for (qDto in bank.questions) {
                val existing = questionDao.getById(qDto.id)
                val incoming = qDto.toDomain(DataSource.USER, now)
                if (existing == null) {
                    questionDao.upsert(incoming.toEntity(json))
                    replaceTags(tagDao, incoming.id, incoming.tags)
                    imported++
                } else if (policy == ImportConflictPolicy.OVERWRITE_ALL) {
                    // 覆盖只更新题目内容，不动做题记录（FR-DATA-04）
                    questionDao.upsert(
                        incoming.toEntity(json).copy(
                            source = existing.source,
                            isHidden = existing.isHidden,
                            isModified = if (existing.source == DataSource.BUILTIN.name) 1 else existing.isModified,
                            createdAt = existing.createdAt,
                            updatedAt = now,
                        ),
                    )
                    replaceTags(tagDao, incoming.id, incoming.tags)
                    imported++
                }
            }
        }
        return imported
    }

    suspend fun exportBank(scope: ExportScope, categoryId: String? = null): String {
        val categories = db.categoryDao().getAll().map { it.toDomain() }
        val allQuestions = db.questionDao().getAll().filter { it.isHidden == 0 && it.reviewStatus == null }
        val tagDao = db.tagDao()

        val filteredQuestions = when (scope) {
            ExportScope.ALL -> allQuestions
            ExportScope.USER_ONLY -> allQuestions.filter { it.source == DataSource.USER.name }
            ExportScope.BY_CATEGORY -> {
                val childIds = categories.filter { it.parentId == categoryId }.map { it.id }.toSet()
                val targetIds = setOfNotNull(categoryId) + childIds
                allQuestions.filter { it.categoryId in targetIds }
            }
        }

        val usedCatIds = filteredQuestions.map { it.categoryId }.toSet()
        val exportCategories = categories.filter {
            scope == ExportScope.ALL || it.id in usedCatIds ||
                categories.any { c -> c.id in usedCatIds && c.parentId == it.id }
        }

        val dto = QuestionBankDto(
            schemaVersion = 1,
            name = "GoDrill 导出题库",
            categories = exportCategories.map { it.toDto() },
            questions = filteredQuestions.map { q ->
                q.toDomain(json, tagDao.getTagNamesForQuestion(q.id)).toDto()
            },
        )
        return json.encodeToString(dto)
    }

    private suspend fun replaceTags(
        tagDao: com.godrill.app.core.database.dao.TagDao,
        questionId: String,
        tags: List<String>,
    ) {
        tagDao.deleteLinksForQuestion(questionId)
        val links = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().map { name ->
            val existing = tagDao.findByName(name)
            val tagId = existing?.id ?: tagDao.insertTag(TagEntity(name = name)).let { inserted ->
                if (inserted > 0) inserted else tagDao.findByName(name)!!.id
            }
            QuestionTagEntity(questionId = questionId, tagId = tagId)
        }
        if (links.isNotEmpty()) tagDao.insertQuestionTags(links)
    }
}
