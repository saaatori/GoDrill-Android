package com.godrill.app.domain.usecase

import androidx.room.withTransaction
import com.godrill.app.core.database.GoDrillDatabase
import com.godrill.app.core.time.LogicalDayProvider
import com.godrill.app.domain.model.DataSource
import com.godrill.app.domain.model.SessionStatus
import kotlinx.serialization.json.Json
import javax.inject.Inject

/**
 * 题目删除与级联清理（§9.8）：
 * - BUILTIN：软删除（is_hidden = 1），保留全部历史记录
 * - USER：单事务真删除 7 张关联表 + question，并清理 IN_PROGRESS 会话引用
 */
class DeleteQuestionUseCase @Inject constructor(
    private val db: GoDrillDatabase,
    private val logicalDayProvider: LogicalDayProvider,
    private val json: Json,
) {
    suspend operator fun invoke(questionId: String) {
        val now = logicalDayProvider.nowMillis()
        db.withTransaction {
            val question = db.questionDao().getById(questionId) ?: return@withTransaction
            if (question.source == DataSource.BUILTIN.name) {
                db.questionDao().setHidden(questionId, 1, now)
            } else {
                db.tagDao().deleteLinksForQuestion(questionId)
                db.attemptDao().deleteByQuestion(questionId)
                db.reviewStateDao().deleteByQuestion(questionId)
                db.wrongBookDao().deleteByQuestion(questionId)
                db.favoriteDao().deleteByQuestion(questionId)
                db.noteDao().deleteByQuestion(questionId)
                db.aiGradingDao().deleteByQuestion(questionId)
                db.questionDao().deleteById(questionId)

                // 清理所有进行中会话的题目引用
                val activeSessions = db.practiceSessionDao().getAllActive()
                for (session in activeSessions) {
                    val ids = runCatching { json.decodeFromString<List<String>>(session.questionIds) }
                        .getOrDefault(emptyList())
                    val removedIndex = ids.indexOf(questionId)
                    if (removedIndex >= 0) {
                        val remaining = ids.filterNot { it == questionId }
                        if (remaining.isEmpty()) {
                            db.practiceSessionDao().update(
                                session.copy(
                                    questionIds = "[]",
                                    currentIndex = 0,
                                    status = SessionStatus.FINISHED.name,
                                    finishedAt = now,
                                ),
                            )
                        } else {
                            val adjustedIndex = when {
                                removedIndex < session.currentIndex -> (session.currentIndex - 1).coerceAtLeast(0)
                                session.currentIndex >= remaining.size -> remaining.lastIndex
                                else -> session.currentIndex
                            }
                            db.practiceSessionDao().update(
                                session.copy(
                                    questionIds = json.encodeToString(remaining),
                                    currentIndex = adjustedIndex,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}
