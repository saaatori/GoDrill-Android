package com.godrill.app.data.repository

import com.godrill.app.core.database.GoDrillDatabase
import com.godrill.app.core.database.entity.AiChatMessageEntity
import com.godrill.app.core.time.LogicalDayProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class AiChatMessage(
    val id: Long,
    val role: String,
    val content: String,
    val createdAt: Long,
)

/**
 * AI 解析追问的对话线程（按题持久化）。
 */
@Singleton
class AiChatRepository @Inject constructor(
    private val db: GoDrillDatabase,
    private val logicalDayProvider: LogicalDayProvider,
) {
    fun observeThread(questionId: String): Flow<List<AiChatMessage>> =
        db.aiChatDao().observeByQuestion(questionId).map { list ->
            list.map { AiChatMessage(it.id, it.role, it.content, it.createdAt) }
        }

    suspend fun append(questionId: String, role: String, content: String) {
        db.aiChatDao().insert(
            AiChatMessageEntity(
                questionId = questionId,
                role = role,
                content = content,
                createdAt = logicalDayProvider.nowMillis(),
            ),
        )
    }

    suspend fun getHistory(questionId: String): List<Pair<String, String>> =
        db.aiChatDao().observeByQuestion(questionId).first().map { it.role to it.content }

    suspend fun clearThread(questionId: String) {
        db.aiChatDao().deleteByQuestion(questionId)
    }
}
