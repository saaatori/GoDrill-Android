package com.godrill.app.data.repository

import com.godrill.app.core.database.GoDrillDatabase
import com.godrill.app.core.time.LogicalDayProvider
import com.godrill.app.data.mapper.toDomain
import com.godrill.app.data.mapper.toEntity
import com.godrill.app.domain.model.AiGradingRecord
import com.godrill.app.domain.model.Attempt
import com.godrill.app.domain.model.PracticeSession
import com.godrill.app.domain.model.ReviewState
import com.godrill.app.domain.model.SessionStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PracticeRepository @Inject constructor(
    private val db: GoDrillDatabase,
    private val logicalDayProvider: LogicalDayProvider,
    private val json: Json,
) {
    private val sessionDao = db.practiceSessionDao()
    private val attemptDao = db.attemptDao()
    private val reviewStateDao = db.reviewStateDao()
    private val aiGradingDao = db.aiGradingDao()

    fun observeActiveSession(): Flow<PracticeSession?> =
        sessionDao.observeActive().map { it?.toDomain(json) }

    suspend fun getSession(sessionId: String): PracticeSession? =
        sessionDao.getById(sessionId)?.toDomain(json)

    suspend fun saveSession(session: PracticeSession) {
        sessionDao.upsert(session.toEntity(json))
    }

    suspend fun abandonActiveSessions() {
        sessionDao.abandonAllActive(logicalDayProvider.nowMillis())
    }

    suspend fun finishSession(sessionId: String) {
        val current = sessionDao.getById(sessionId) ?: return
        sessionDao.update(
            current.copy(
                status = SessionStatus.FINISHED.name,
                finishedAt = logicalDayProvider.nowMillis(),
            ),
        )
    }

    suspend fun updateSessionIndex(sessionId: String, index: Int) {
        val current = sessionDao.getById(sessionId) ?: return
        sessionDao.update(current.copy(currentIndex = index))
    }

    suspend fun getSessionAttempts(sessionId: String): List<Attempt> =
        attemptDao.getBySession(sessionId).map { it.toDomain() }

    fun observeQuestionAttempts(questionId: String): Flow<List<Attempt>> =
        attemptDao.observeByQuestion(questionId).map { list -> list.map { it.toDomain() } }

    fun observeReviewState(questionId: String): Flow<ReviewState?> =
        reviewStateDao.observeByQuestion(questionId).map { it?.toDomain() }

    fun observeDueCount(): Flow<Int> =
        reviewStateDao.observeDueCount(logicalDayProvider.today())

    fun observeDailyReviewedCount(): Flow<Int> =
        attemptDao.observeDailyReviewedCount(logicalDayProvider.today())

    fun observeAiGradings(questionId: String): Flow<List<AiGradingRecord>> =
        aiGradingDao.observeByQuestion(questionId).map { list -> list.map { it.toDomain(json) } }

    suspend fun getAiGrading(id: Long): AiGradingRecord? =
        aiGradingDao.getById(id)?.toDomain(json)
}
