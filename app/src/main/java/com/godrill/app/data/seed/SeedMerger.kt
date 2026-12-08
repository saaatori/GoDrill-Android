package com.godrill.app.data.seed

import android.content.Context
import androidx.room.withTransaction
import com.godrill.app.core.database.GoDrillDatabase
import com.godrill.app.core.database.entity.QuestionTagEntity
import com.godrill.app.core.database.entity.TagEntity
import com.godrill.app.core.datastore.SettingsDataSource
import com.godrill.app.core.time.LogicalDayProvider
import com.godrill.app.data.bank.CategoryDto
import com.godrill.app.data.bank.QuestionBankDto
import com.godrill.app.data.bank.toDomain
import com.godrill.app.data.mapper.toEntity
import com.godrill.app.domain.model.DataSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SeedLoader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) {
    fun loadSeedBank(): QuestionBankDto {
        val raw = context.assets.open("seed/bank.json").bufferedReader().use { it.readText() }
        return json.decodeFromString<QuestionBankDto>(raw)
    }

    fun findSeedCategory(categoryId: String): CategoryDto? =
        runCatching { loadSeedBank().categories.firstOrNull { it.id == categoryId } }.getOrNull()
}

/**
 * 种子题库增量合并器（§9.4）。
 */
@Singleton
class SeedMerger @Inject constructor(
    private val db: GoDrillDatabase,
    private val seedLoader: SeedLoader,
    private val settingsDataSource: SettingsDataSource,
    private val logicalDayProvider: LogicalDayProvider,
    private val json: Json,
) {
    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    suspend fun checkAndMergeIfNeeded() {
        val seedBank = runCatching { seedLoader.loadSeedBank() }.getOrNull() ?: return
        val bankVersion = seedBank.bankVersion ?: 1
        val currentVersion = settingsDataSource.getSettings().seedVersion
        if (bankVersion <= currentVersion) return

        _isImporting.value = true
        try {
            merge(seedBank)
            settingsDataSource.setSeedVersion(bankVersion)
        } finally {
            _isImporting.value = false
        }
    }

    suspend fun merge(seedBank: QuestionBankDto) {
        val now = logicalDayProvider.nowMillis()
        val categoryDao = db.categoryDao()
        val questionDao = db.questionDao()
        val tagDao = db.tagDao()

        db.withTransaction {
            // 1. 合并分类
            for (c in seedBank.categories) {
                val existing = categoryDao.getById(c.id)
                when {
                    existing == null -> categoryDao.upsert(c.toDomain(DataSource.BUILTIN).toEntity())
                    existing.source == DataSource.USER.name -> Unit
                    existing.source == DataSource.BUILTIN.name && existing.isModified == 1 -> Unit
                    else -> categoryDao.upsert(
                        existing.copy(
                            parentId = c.parentId,
                            name = c.name,
                            sortOrder = c.sortOrder,
                        ),
                    )
                }
            }

            // 2. 合并题目
            for (qDto in seedBank.questions) {
                val existing = questionDao.getById(qDto.id)
                val incoming = qDto.toDomain(DataSource.BUILTIN, now)
                when {
                    existing == null -> {
                        questionDao.upsert(incoming.toEntity(json))
                        replaceTags(tagDao, incoming.id, incoming.tags)
                    }
                    existing.isModified == 1 -> Unit
                    qDto.contentVersion > existing.contentVersion -> {
                        val updated = incoming.toEntity(json).copy(
                            isHidden = existing.isHidden,
                            createdAt = existing.createdAt,
                            updatedAt = now,
                        )
                        questionDao.upsert(updated)
                        replaceTags(tagDao, incoming.id, incoming.tags)
                    }
                    else -> Unit
                }
            }
        }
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
        if (links.isNotEmpty()) {
            tagDao.insertQuestionTags(links)
        }
    }
}
