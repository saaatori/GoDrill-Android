package com.godrill.app.domain.usecase

import androidx.room.withTransaction
import com.godrill.app.core.database.GoDrillDatabase
import com.godrill.app.core.database.entity.AttemptEntity
import com.godrill.app.core.database.entity.WrongBookEntity
import com.godrill.app.core.time.LogicalDayProvider
import com.godrill.app.data.mapper.toDomain
import com.godrill.app.data.mapper.toEntity
import com.godrill.app.domain.judge.AnswerJudge
import com.godrill.app.domain.judge.JudgeResult
import com.godrill.app.domain.judge.UserAnswer
import com.godrill.app.domain.model.Question
import com.godrill.app.domain.model.SelfRating
import com.godrill.app.domain.review.ReviewScheduler
import kotlinx.serialization.json.Json
import javax.inject.Inject

data class SubmitAnswerResult(
    val attemptId: Long,
    val judgeResult: JudgeResult?,
    val quality: Int,
    val removedFromWrongBook: Boolean,
)

/**
 * 提交答案核心事务（§9.1、§9.3、§11.4）：
 * 1. 客观题判分；主观题使用自评质量分
 * 2. 插入 attempt
 * 3. 同一逻辑日首次作答时更新 SM-2 review_state
 * 4. 客观题更新 wrong_book（答错加入/计数+1，连续答对 3 次自动移出）
 */
class SubmitAnswerUseCase @Inject constructor(
    private val db: GoDrillDatabase,
    private val answerJudge: AnswerJudge,
    private val reviewScheduler: ReviewScheduler,
    private val logicalDayProvider: LogicalDayProvider,
    private val json: Json,
) {
    suspend operator fun invoke(
        question: Question,
        userAnswer: UserAnswer,
        selfRating: SelfRating? = null,
        sessionId: String? = null,
        durationMs: Long = 0L,
    ): SubmitAnswerResult {
        val now = logicalDayProvider.nowMillis()
        val today = logicalDayProvider.today()

        val judgeResult = if (question.type.isObjective) {
            answerJudge.judge(question, userAnswer)
        } else {
            null
        }
        val quality = judgeResult?.quality ?: (selfRating ?: SelfRating.REMEMBERED).quality

        val encodedUserAnswer = when (userAnswer) {
            is UserAnswer.Choice -> json.encodeToString(userAnswer.selectedKeys.sorted())
            is UserAnswer.TrueFalse -> json.encodeToString(userAnswer.value)
            is UserAnswer.Text -> userAnswer.content
        }

        var attemptId = 0L
        var removedFromWrongBook = false

        db.withTransaction {
            val attemptDao = db.attemptDao()
            val reviewStateDao = db.reviewStateDao()
            val wrongBookDao = db.wrongBookDao()

            val existingTodayCount = attemptDao.countForQuestionOnDay(question.id, today)

            attemptId = attemptDao.insert(
                AttemptEntity(
                    questionId = question.id,
                    sessionId = sessionId,
                    userAnswer = encodedUserAnswer,
                    isCorrect = judgeResult?.isCorrect?.let { if (it) 1 else 0 },
                    choiceResult = judgeResult?.choiceResult?.name,
                    selfRating = quality,
                    durationMs = durationMs,
                    logicalDay = today,
                    answeredAt = now,
                ),
            )

            // 同一逻辑日内只有第一次作答更新 SM-2 状态（§9.1）
            if (existingTodayCount == 0) {
                val currentState = reviewStateDao.getByQuestion(question.id)?.toDomain()
                val nextState = reviewScheduler.schedule(
                    current = currentState,
                    questionId = question.id,
                    quality = quality,
                    todayLogicalDay = today,
                    reviewedAtMillis = now,
                )
                reviewStateDao.upsert(nextState.toEntity())
            }

            // 错题本规则（仅客观题，§9.3）
            if (judgeResult != null) {
                val existingWrong = wrongBookDao.getByQuestion(question.id)
                if (!judgeResult.isCorrect) {
                    if (existingWrong == null) {
                        wrongBookDao.upsert(
                            WrongBookEntity(
                                questionId = question.id,
                                wrongCount = 1,
                                consecutiveCorrect = 0,
                                lastWrongAt = now,
                                addedAt = now,
                            ),
                        )
                    } else {
                        wrongBookDao.upsert(
                            existingWrong.copy(
                                wrongCount = existingWrong.wrongCount + 1,
                                consecutiveCorrect = 0,
                                lastWrongAt = now,
                            ),
                        )
                    }
                } else if (existingWrong != null) {
                    val nextStreak = existingWrong.consecutiveCorrect + 1
                    if (nextStreak >= 3) {
                        wrongBookDao.deleteByQuestion(question.id)
                        removedFromWrongBook = true
                    } else {
                        wrongBookDao.upsert(existingWrong.copy(consecutiveCorrect = nextStreak))
                    }
                }
            }
        }

        return SubmitAnswerResult(
            attemptId = attemptId,
            judgeResult = judgeResult,
            quality = quality,
            removedFromWrongBook = removedFromWrongBook,
        )
    }
}
