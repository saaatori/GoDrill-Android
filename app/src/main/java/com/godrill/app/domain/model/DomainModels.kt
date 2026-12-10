package com.godrill.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class QuestionType {
    SINGLE_CHOICE,
    MULTI_CHOICE,
    TRUE_FALSE,
    CODE_READING,
    SHORT_ANSWER,
    SCENARIO;

    val isObjective: Boolean
        get() = this != SHORT_ANSWER && this != SCENARIO

    val isChoiceType: Boolean
        get() = this == SINGLE_CHOICE || this == MULTI_CHOICE || this == CODE_READING
}

@Serializable
enum class AnswerMode {
    SINGLE,
    MULTI,
}

@Serializable
enum class DataSource {
    BUILTIN,
    USER,
    AI,
}

@Serializable
enum class ChoiceResult {
    CORRECT,
    MISSED,
    WRONG,
}

@Serializable
enum class PracticeMode {
    SEQUENTIAL,
    RANDOM,
    WRONG_BOOK,
    FAVORITE,
    DAILY_REVIEW,
    SINGLE,
}

@Serializable
enum class SessionStatus {
    IN_PROGRESS,
    FINISHED,
    ABANDONED,
}

enum class MasteryLevel {
    UNLEARNED,
    LEARNING,
    MASTERED,
}

enum class SelfRating(val quality: Int) {
    FORGOT(1),
    VAGUE(3),
    REMEMBERED(4),
    MASTERED(5);

    companion object {
        fun fromQuality(quality: Int): SelfRating =
            entries.firstOrNull { it.quality == quality } ?: REMEMBERED
    }
}

@Serializable
data class QuestionOption(
    val key: String,
    val text: String,
)

data class Category(
    val id: String,
    val parentId: String?,
    val name: String,
    val sortOrder: Int = 0,
    val source: DataSource = DataSource.BUILTIN,
    val isModified: Boolean = false,
)

data class Question(
    val id: String,
    val type: QuestionType,
    val categoryId: String,
    val difficulty: Int,
    val stem: String,
    val options: List<QuestionOption>? = null,
    val answerMode: AnswerMode? = null,
    val choiceAnswer: List<String>? = null,
    val booleanAnswer: Boolean? = null,
    val referenceAnswer: String? = null,
    val keyPoints: List<String>? = null,
    val explanation: String? = null,
    val tags: List<String> = emptyList(),
    val sortOrder: Int = 0,
    val source: DataSource = DataSource.BUILTIN,
    val contentVersion: Int = 1,
    val isModified: Boolean = false,
    val isHidden: Boolean = false,
    /** AI 出题草稿的审核状态；NULL = 正式题目，PENDING_REVIEW = 待审核 */
    val reviewStatus: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    val isMultiSelect: Boolean
        get() = when (type) {
            QuestionType.MULTI_CHOICE -> true
            QuestionType.CODE_READING -> answerMode == AnswerMode.MULTI
            else -> false
        }
}

data class ReviewState(
    val questionId: String,
    val repetitions: Int = 0,
    val easeFactor: Double = 2.5,
    val intervalDays: Int = 0,
    val dueDay: Long = 0L,
    val lapses: Int = 0,
    val lastReviewedAt: Long = 0L,
) {
    val masteryLevel: MasteryLevel
        get() = if (intervalDays >= 21) MasteryLevel.MASTERED else MasteryLevel.LEARNING
}

data class WrongBookItem(
    val questionId: String,
    val wrongCount: Int,
    val consecutiveCorrect: Int,
    val lastWrongAt: Long,
    val addedAt: Long,
)

data class Attempt(
    val id: Long = 0L,
    val questionId: String,
    val sessionId: String? = null,
    val userAnswer: String? = null,
    val isCorrect: Boolean? = null,
    val choiceResult: ChoiceResult? = null,
    val selfRating: Int,
    val durationMs: Long = 0L,
    val logicalDay: Long,
    val answeredAt: Long,
)

data class PracticeSession(
    val id: String,
    val mode: PracticeMode,
    val filterJson: String = "{}",
    val questionIds: List<String>,
    val currentIndex: Int = 0,
    val status: SessionStatus = SessionStatus.IN_PROGRESS,
    val startedAt: Long = 0L,
    val finishedAt: Long? = null,
)

@Serializable
data class AiGradingPayload(
    val score: Int,
    val hitPoints: List<String> = emptyList(),
    val missedPoints: List<String> = emptyList(),
    val mistakes: List<String> = emptyList(),
    val suggestions: String = "",
    val modelAnswer: String = "",
)

data class AiGradingRecord(
    val id: Long = 0L,
    val questionId: String,
    val attemptId: Long? = null,
    val userAnswer: String,
    val score: Int,
    val result: AiGradingPayload,
    val model: String,
    val createdAt: Long,
)
