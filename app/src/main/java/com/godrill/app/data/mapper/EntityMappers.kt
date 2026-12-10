package com.godrill.app.data.mapper

import com.godrill.app.core.database.entity.AiGradingEntity
import com.godrill.app.core.database.entity.AttemptEntity
import com.godrill.app.core.database.entity.CategoryEntity
import com.godrill.app.core.database.entity.PracticeSessionEntity
import com.godrill.app.core.database.entity.QuestionEntity
import com.godrill.app.core.database.entity.ReviewStateEntity
import com.godrill.app.core.database.entity.WrongBookEntity
import com.godrill.app.domain.model.AiGradingPayload
import com.godrill.app.domain.model.AiGradingRecord
import com.godrill.app.domain.model.AnswerMode
import com.godrill.app.domain.model.Attempt
import com.godrill.app.domain.model.Category
import com.godrill.app.domain.model.ChoiceResult
import com.godrill.app.domain.model.DataSource
import com.godrill.app.domain.model.PracticeMode
import com.godrill.app.domain.model.PracticeSession
import com.godrill.app.domain.model.Question
import com.godrill.app.domain.model.QuestionOption
import com.godrill.app.domain.model.QuestionType
import com.godrill.app.domain.model.ReviewState
import com.godrill.app.domain.model.SessionStatus
import com.godrill.app.domain.model.WrongBookItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive

fun CategoryEntity.toDomain(): Category = Category(
    id = id,
    parentId = parentId,
    name = name,
    sortOrder = sortOrder,
    source = runCatching { DataSource.valueOf(source) }.getOrDefault(DataSource.BUILTIN),
    isModified = isModified == 1,
)

fun Category.toEntity(): CategoryEntity = CategoryEntity(
    id = id,
    parentId = parentId,
    name = name,
    sortOrder = sortOrder,
    source = source.name,
    isModified = if (isModified) 1 else 0,
)

fun QuestionEntity.toDomain(json: Json, tags: List<String> = emptyList()): Question {
    val qType = QuestionType.valueOf(type)
    val parsedOptions = options?.let {
        runCatching { json.decodeFromString<List<QuestionOption>>(it) }.getOrNull()
    }
    var choiceAnswer: List<String>? = null
    var booleanAnswer: Boolean? = null
    val rawAnswer = answer
    if (!rawAnswer.isNullOrBlank()) {
        runCatching {
            val element = json.parseToJsonElement(rawAnswer)
            when {
                element is JsonArray -> choiceAnswer = element.map { it.jsonPrimitive.content }
                element is JsonPrimitive && element.booleanOrNull != null -> booleanAnswer = element.booleanOrNull
            }
        }
    }
    val parsedKeyPoints = keyPoints?.let {
        runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
    }
    return Question(
        id = id,
        type = qType,
        categoryId = categoryId,
        difficulty = difficulty,
        stem = stem,
        options = parsedOptions,
        answerMode = answerMode?.let { runCatching { AnswerMode.valueOf(it) }.getOrNull() },
        choiceAnswer = choiceAnswer,
        booleanAnswer = booleanAnswer,
        referenceAnswer = referenceAnswer,
        keyPoints = parsedKeyPoints,
        explanation = explanation,
        tags = tags,
        sortOrder = sortOrder,
        source = runCatching { DataSource.valueOf(source) }.getOrDefault(DataSource.BUILTIN),
        contentVersion = contentVersion,
        isModified = isModified == 1,
        isHidden = isHidden == 1,
        reviewStatus = reviewStatus,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
}

fun Question.toEntity(json: Json): QuestionEntity {
    val encodedAnswer: String? = when {
        choiceAnswer != null -> json.encodeToString(choiceAnswer)
        booleanAnswer != null -> json.encodeToString(booleanAnswer)
        else -> null
    }
    return QuestionEntity(
        id = id,
        type = type.name,
        categoryId = categoryId,
        difficulty = difficulty,
        stem = stem,
        options = options?.let { json.encodeToString(it) },
        answerMode = answerMode?.name,
        answer = encodedAnswer,
        referenceAnswer = referenceAnswer,
        keyPoints = keyPoints?.let { json.encodeToString(it) },
        explanation = explanation,
        sortOrder = sortOrder,
        source = source.name,
        contentVersion = contentVersion,
        isModified = if (isModified) 1 else 0,
        isHidden = if (isHidden) 1 else 0,
        reviewStatus = reviewStatus,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
}

fun ReviewStateEntity.toDomain(): ReviewState = ReviewState(
    questionId = questionId,
    repetitions = repetitions,
    easeFactor = easeFactor,
    intervalDays = intervalDays,
    dueDay = dueDay,
    lapses = lapses,
    lastReviewedAt = lastReviewedAt,
)

fun ReviewState.toEntity(): ReviewStateEntity = ReviewStateEntity(
    questionId = questionId,
    repetitions = repetitions,
    easeFactor = easeFactor,
    intervalDays = intervalDays,
    dueDay = dueDay,
    lapses = lapses,
    lastReviewedAt = lastReviewedAt,
)

fun WrongBookEntity.toDomain(): WrongBookItem = WrongBookItem(
    questionId = questionId,
    wrongCount = wrongCount,
    consecutiveCorrect = consecutiveCorrect,
    lastWrongAt = lastWrongAt,
    addedAt = addedAt,
)

fun AttemptEntity.toDomain(): Attempt = Attempt(
    id = id,
    questionId = questionId,
    sessionId = sessionId,
    userAnswer = userAnswer,
    isCorrect = isCorrect?.let { it == 1 },
    choiceResult = choiceResult?.let { runCatching { ChoiceResult.valueOf(it) }.getOrNull() },
    selfRating = selfRating,
    durationMs = durationMs,
    logicalDay = logicalDay,
    answeredAt = answeredAt,
)

fun Attempt.toEntity(): AttemptEntity = AttemptEntity(
    id = id,
    questionId = questionId,
    sessionId = sessionId,
    userAnswer = userAnswer,
    isCorrect = isCorrect?.let { if (it) 1 else 0 },
    choiceResult = choiceResult?.name,
    selfRating = selfRating,
    durationMs = durationMs,
    logicalDay = logicalDay,
    answeredAt = answeredAt,
)

fun PracticeSessionEntity.toDomain(json: Json): PracticeSession = PracticeSession(
    id = id,
    mode = runCatching { PracticeMode.valueOf(mode) }.getOrDefault(PracticeMode.RANDOM),
    filterJson = filter,
    questionIds = runCatching { json.decodeFromString<List<String>>(questionIds) }.getOrDefault(emptyList()),
    currentIndex = currentIndex,
    status = runCatching { SessionStatus.valueOf(status) }.getOrDefault(SessionStatus.IN_PROGRESS),
    startedAt = startedAt,
    finishedAt = finishedAt,
)

fun PracticeSession.toEntity(json: Json): PracticeSessionEntity = PracticeSessionEntity(
    id = id,
    mode = mode.name,
    filter = filterJson,
    questionIds = json.encodeToString(questionIds),
    currentIndex = currentIndex,
    status = status.name,
    startedAt = startedAt,
    finishedAt = finishedAt,
)

fun AiGradingEntity.toDomain(json: Json): AiGradingRecord = AiGradingRecord(
    id = id,
    questionId = questionId,
    attemptId = attemptId,
    userAnswer = userAnswer,
    score = score,
    result = runCatching { json.decodeFromString<AiGradingPayload>(result) }
        .getOrDefault(AiGradingPayload(score = score)),
    model = model,
    createdAt = createdAt,
)
