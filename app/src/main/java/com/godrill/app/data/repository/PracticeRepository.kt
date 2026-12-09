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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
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

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeDueCount(): Flow<Int> =
        currentLogicalDayFlow().flatMapLatest { today ->
            reviewStateDao.observeDueCount(today)
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeDailyReviewedCount(): Flow<Int> =
        currentLogicalDayFlow().flatMapLatest { today ->
            attemptDao.observeDailyReviewedCount(today)
        }

    /**
     * 持续输出的“今天”逻辑日：跨过凌晨 4:00 边界（或系统时钟变化）后，
     * 会让下游 Flow 以新的一天重新查询，避免首页停留在昨天的复习数。
     * 以 60 秒粒度轮询，仅在下游收集期间运行。
     */
    private fun currentLogicalDayFlow(): Flow<Long> = flow {
        while (true) {
            emit(logicalDayProvider.today())
            delay(60_000)
        }
    }

    fun observeAiGradings(questionId: String): Flow<List<AiGradingRecord>> =
        aiGradingDao.observeByQuestion(questionId).map { list -> list.map { it.toDomain(json) } }

    suspend fun getAiGrading(id: Long): AiGradingRecord? =
        aiGradingDao.getById(id)?.toDomain(json)
}
