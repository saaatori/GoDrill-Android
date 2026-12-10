package com.godrill.app.domain.usecase

import com.godrill.app.core.database.GoDrillDatabase
import com.godrill.app.core.datastore.SettingsDataSource
import com.godrill.app.core.time.LogicalDayProvider
import com.godrill.app.data.mapper.toEntity
import com.godrill.app.domain.model.PracticeMode
import com.godrill.app.domain.model.PracticeSession
import com.godrill.app.domain.model.QuestionType
import com.godrill.app.domain.model.SessionStatus
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject

@Serializable
data class PracticeFilter(
    val categoryIds: List<String> = emptyList(),
    val difficulties: List<Int> = emptyList(),
    val types: List<QuestionType> = emptyList(),
    val onlyUnattempted: Boolean = false,
    val onlyWrongBefore: Boolean = false,
    val title: String = "",
)

/**
 * 构建并持久化一个新的练习会话（支持顺序 / 随机 / 错题 / 收藏 / 每日复习 / 单题）。
 */
class BuildPracticeSessionUseCase @Inject constructor(
    private val db: GoDrillDatabase,
    private val settingsDataSource: SettingsDataSource,
    private val logicalDayProvider: LogicalDayProvider,
    private val json: Json,
) {
    suspend operator fun invoke(
        mode: PracticeMode,
        filter: PracticeFilter = PracticeFilter(),
        singleQuestionId: String? = null,
    ): PracticeSession? {
        val settings = settingsDataSource.getSettings()
        val sessionSize = settings.sessionSize.coerceAtLeast(1)
        val now = logicalDayProvider.nowMillis()
        val today = logicalDayProvider.today()

        val allCategories = db.categoryDao().getAll()
        val expandedCategoryIds = expandCategoryIds(filter.categoryIds, allCategories.associate { it.id to it.parentId })

        val questionIds: List<String> = when (mode) {
            PracticeMode.SINGLE -> listOfNotNull(singleQuestionId)

            PracticeMode.DAILY_REVIEW -> {
                val reviewedToday = db.attemptDao().getDailyReviewedCount(today)
                val remaining = (settings.dailyReviewLimit - reviewedToday).coerceAtLeast(0)
                if (remaining == 0) emptyList()
                else db.reviewStateDao().getDueQuestionIds(today, minOf(remaining, sessionSize))
            }

            PracticeMode.WRONG_BOOK -> {
                val wrongIds = db.wrongBookDao().getAll().map { it.questionId }.toSet()
                db.questionDao().getAll()
                    .filter { it.isHidden == 0 && it.reviewStatus == null && it.id in wrongIds }
                    .filter { expandedCategoryIds.isEmpty() || it.categoryId in expandedCategoryIds }
                    .map { it.id }
                    .shuffled()
                    .take(sessionSize)
            }

            PracticeMode.FAVORITE -> {
                val favIds = db.favoriteDao().getAll().map { it.questionId }.toSet()
                db.questionDao().getAll()
                    .filter { it.isHidden == 0 && it.reviewStatus == null && it.id in favIds }
                    .filter { expandedCategoryIds.isEmpty() || it.categoryId in expandedCategoryIds }
                    .map { it.id }
                    .shuffled()
                    .take(sessionSize)
            }

            PracticeMode.SEQUENTIAL, PracticeMode.RANDOM -> {
                val attemptedIds = db.attemptDao().getAll().map { it.questionId }.toSet()
                val wrongIds = db.wrongBookDao().getAll().map { it.questionId }.toSet()
                val candidates = db.questionDao().getAll()
                    .filter { it.isHidden == 0 && it.reviewStatus == null }
                    .filter { expandedCategoryIds.isEmpty() || it.categoryId in expandedCategoryIds }
                    .filter { filter.difficulties.isEmpty() || it.difficulty in filter.difficulties }
                    .filter { filter.types.isEmpty() || QuestionType.valueOf(it.type) in filter.types }
                    .filter { !filter.onlyUnattempted || it.id !in attemptedIds }
                    .filter { !filter.onlyWrongBefore || it.id in wrongIds }
                    .map { it.id }

                if (mode == PracticeMode.RANDOM) {
                    candidates.shuffled().take(sessionSize)
                } else {
                    candidates.take(sessionSize)
                }
            }
        }

        if (questionIds.isEmpty()) return null

        db.practiceSessionDao().abandonAllActive(now)
        val session = PracticeSession(
            id = UUID.randomUUID().toString(),
            mode = mode,
            filterJson = json.encodeToString(filter),
            questionIds = questionIds,
            currentIndex = 0,
            status = SessionStatus.IN_PROGRESS,
            startedAt = now,
            finishedAt = null,
        )
        db.practiceSessionDao().upsert(session.toEntity(json))
        return session
    }

    private fun expandCategoryIds(selected: List<String>, parentMap: Map<String, String?>): Set<String> {
        if (selected.isEmpty()) return emptySet()
        val result = selected.toMutableSet()
        for ((id, parentId) in parentMap) {
            if (parentId != null && parentId in result) {
                result.add(id)
            }
        }
        return result
    }
}
