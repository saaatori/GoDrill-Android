package com.godrill.app.data.bank

import com.godrill.app.domain.model.AnswerMode
import com.godrill.app.domain.model.Category
import com.godrill.app.domain.model.DataSource
import com.godrill.app.domain.model.Question
import com.godrill.app.domain.model.QuestionOption
import com.godrill.app.domain.model.QuestionType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class QuestionBankDto(
    val schemaVersion: Int,
    val bankVersion: Int? = null,
    val name: String? = null,
    val description: String? = null,
    val categories: List<CategoryDto> = emptyList(),
    val questions: List<QuestionDto> = emptyList(),
)

@Serializable
data class CategoryDto(
    val id: String,
    val parentId: String? = null,
    val name: String,
    val sortOrder: Int = 0,
)

@Serializable
data class QuestionDto(
    val id: String,
    val type: String,
    val categoryId: String,
    val difficulty: Int,
    val tags: List<String> = emptyList(),
    val stem: String,
    val options: List<QuestionOption>? = null,
    val answerMode: String? = null,
    val answer: JsonElement? = null,
    val referenceAnswer: String? = null,
    val keyPoints: List<String>? = null,
    val explanation: String? = null,
    val sortOrder: Int = 0,
    val contentVersion: Int = 1,
)

fun CategoryDto.toDomain(source: DataSource): Category = Category(
    id = id,
    parentId = parentId,
    name = name,
    sortOrder = sortOrder,
    source = source,
    isModified = false,
)

fun QuestionDto.toDomain(source: DataSource, nowMillis: Long): Question {
    val qType = QuestionType.valueOf(type)
    var choiceAnswer: List<String>? = null
    var booleanAnswer: Boolean? = null
    when (answer) {
        is JsonArray -> choiceAnswer = answer.map { it.jsonPrimitive.content }
        is JsonPrimitive -> booleanAnswer = answer.booleanOrNull
        else -> Unit
    }
    return Question(
        id = id,
        type = qType,
        categoryId = categoryId,
        difficulty = difficulty,
        stem = stem,
        options = options,
        answerMode = answerMode?.let { AnswerMode.valueOf(it) },
        choiceAnswer = choiceAnswer,
        booleanAnswer = booleanAnswer,
        referenceAnswer = referenceAnswer,
        keyPoints = keyPoints,
        explanation = explanation,
        tags = tags,
        sortOrder = sortOrder,
        source = source,
        contentVersion = contentVersion,
        isModified = false,
        isHidden = false,
        createdAt = nowMillis,
        updatedAt = nowMillis,
    )
}

fun Question.toDto(): QuestionDto {
    val answerEl: JsonElement? = when {
        choiceAnswer != null -> JsonArray(choiceAnswer.map { JsonPrimitive(it) })
        booleanAnswer != null -> JsonPrimitive(booleanAnswer)
        else -> null
    }
    return QuestionDto(
        id = id,
        type = type.name,
        categoryId = categoryId,
        difficulty = difficulty,
        tags = tags,
        stem = stem,
        options = options,
        answerMode = answerMode?.name,
        answer = answerEl,
        referenceAnswer = referenceAnswer,
        keyPoints = keyPoints,
        explanation = explanation,
        sortOrder = sortOrder,
        contentVersion = contentVersion,
    )
}

fun Category.toDto(): CategoryDto = CategoryDto(
    id = id,
    parentId = parentId,
    name = name,
    sortOrder = sortOrder,
)
