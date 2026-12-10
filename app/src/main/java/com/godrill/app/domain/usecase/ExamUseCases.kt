package com.godrill.app.domain.usecase

import androidx.room.withTransaction
import com.godrill.app.core.database.GoDrillDatabase
import com.godrill.app.core.database.entity.ExamAnswerEntity
import com.godrill.app.core.database.entity.ExamEntity
import com.godrill.app.core.time.LogicalDayProvider
import com.godrill.app.data.mapper.toDomain
import com.godrill.app.domain.judge.UserAnswer
import com.godrill.app.domain.model.Question
import com.godrill.app.domain.model.QuestionType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

/**
 * 模拟考试组卷：仅客观题（单选/多选/判断/代码阅读），排除隐藏与待审核题目。
 */
class BuildExamUseCase @Inject constructor(
    private val db: GoDrillDatabase,
    private val logicalDayProvider: LogicalDayProvider,
    private val json: Json,
) {
    suspend operator fun invoke(
        count: Int,
        categoryIds: List<String> = emptyList(),
        difficulties: List<Int> = emptyList(),
        secondsPerQuestion: Int = 60,
    ): ExamEntity? {
        val allCategories = db.categoryDao().getAll()
        val expanded = expandCategoryIds(categoryIds, allCategories.associate { it.id to it.parentId })

        val candidates = db.questionDao().getAll()
            .asSequence()
            .filter { it.isHidden == 0 && it.reviewStatus == null }
            .filter { QuestionType.valueOf(it.type).isObjective }
            .filter { expanded.isEmpty() || it.categoryId in expanded }
            .filter { difficulties.isEmpty() || it.difficulty in difficulties }
            .map { it.id }
            .toList()
            .shuffled()
            .take(count.coerceIn(1, MAX_QUESTIONS))

        if (candidates.isEmpty()) return null

        val now = logicalDayProvider.nowMillis()
        val durationSec = candidates.size * secondsPerQuestion.coerceAtLeast(15)
        val dateLabel = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(now))
        val exam = ExamEntity(
            id = UUID.randomUUID().toString(),
            title = "模拟考试 · ${candidates.size} 题 · $dateLabel",
            questionIds = json.encodeToString(candidates),
            durationLimitSec = durationSec,
            startedAt = now,
            finishedAt = null,
            status = "IN_PROGRESS",
            totalCount = candidates.size,
            correctCount = 0,
            score = 0,
        )
        db.examDao().upsert(exam)
        return exam
    }

    private fun expandCategoryIds(selected: List<String>, parentMap: Map<String, String?>): Set<String> {
        if (selected.isEmpty()) return emptySet()
        val result = selected.toMutableSet()
        for ((id, parentId) in parentMap) {
            if (parentId != null && parentId in result) result.add(id)
        }
        return result
    }

    companion object {
        const val MAX_QUESTIONS = 100
    }
}

data class ExamGradeResult(
    val total: Int,
    val answered: Int,
    val correct: Int,
    val score: Int,
)

/**
 * 模拟考试交卷：对每道已作答题复用 SubmitAnswerUseCase（判分 + attempt + SM-2 + 错题本），
 * 未作答的题不计对；完成后回写成绩并结束考试。
 */
class SubmitExamUseCase @Inject constructor(
    private val db: GoDrillDatabase,
    private val submitAnswerUseCase: SubmitAnswerUseCase,
    private val logicalDayProvider: LogicalDayProvider,
    private val json: Json,
) {
    suspend operator fun invoke(examId: String): ExamGradeResult? {
        val examDao = db.examDao()
        val exam = examDao.getById(examId) ?: return null
        if (exam.status != "IN_PROGRESS") return null

        val answers = examDao.getAnswers(examId).associateBy { it.questionId }
        val questionIds = runCatching { json.decodeFromString<List<String>>(exam.questionIds) }
            .getOrDefault(emptyList())
        val questionMap = db.questionDao().getAll().associateBy { it.id }
        val now = logicalDayProvider.nowMillis()

        var correct = 0
        db.withTransaction {
            for (qid in questionIds) {
                val entity = questionMap[qid] ?: continue
                val question = entity.toDomain(json, db.tagDao().getTagNamesForQuestion(entity.id))
                val answer = answers[qid] ?: continue // 未作答计 0 分，不写 attempt
                val userAnswer = decodeExamUserAnswer(answer.userAnswer, question) ?: continue

                val result = submitAnswerUseCase(
                    question = question,
                    userAnswer = userAnswer,
                    sessionId = examId,
                    durationMs = answer.durationMs,
                )
                if (result.judgeResult?.isCorrect == true) correct++
            }
            val score = if (questionIds.isEmpty()) 0 else (correct * 100) / questionIds.size
            examDao.finishExam(
                id = examId,
                correctCount = correct,
                score = score,
                finishedAt = now,
            )
        }
        return ExamGradeResult(
            total = questionIds.size,
            answered = answers.size,
            correct = correct,
            score = if (questionIds.isEmpty()) 0 else (correct * 100) / questionIds.size,
        )
    }

    companion object {
        /** 考试作答的编码与 attempt 一致：选择题为 key 数组 JSON，判断题为布尔 JSON */
        fun encodeExamUserAnswer(answer: UserAnswer, json: Json): String = when (answer) {
            is UserAnswer.Choice -> json.encodeToString(answer.selectedKeys.sorted())
            is UserAnswer.TrueFalse -> json.encodeToString(answer.value)
            is UserAnswer.Text -> answer.content
        }

        fun decodeExamUserAnswer(raw: String, question: Question): UserAnswer? {
            return runCatching {
                val element = Json.parseToJsonElement(raw)
                when {
                    element is JsonArray && question.type.isChoiceType ->
                        UserAnswer.Choice(element.map { it.jsonPrimitive.content }.toSet())
                    element is JsonPrimitive && element.booleanOrNull != null ->
                        UserAnswer.TrueFalse(element.booleanOrNull!!)
                    else -> null
                }
            }.getOrNull()
        }
    }
}

/** 供考试中即时落库的答案写入封装 */
class SaveExamAnswerUseCase @Inject constructor(
    private val db: GoDrillDatabase,
    private val logicalDayProvider: LogicalDayProvider,
) {
    suspend operator fun invoke(examId: String, questionId: String, encodedAnswer: String, durationMs: Long) {
        db.examDao().upsertAnswer(
            ExamAnswerEntity(
                examId = examId,
                questionId = questionId,
                userAnswer = encodedAnswer,
                durationMs = durationMs,
                answeredAt = logicalDayProvider.nowMillis(),
            ),
        )
    }
}
