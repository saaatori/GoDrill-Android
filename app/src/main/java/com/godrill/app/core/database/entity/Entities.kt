package com.godrill.app.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "category")
data class CategoryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "parent_id") val parentId: String? = null,
    val name: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    val source: String = "BUILTIN",
    @ColumnInfo(name = "is_modified") val isModified: Int = 0,
)

@Entity(
    tableName = "question",
    indices = [
        Index(value = ["category_id"]),
        Index(value = ["type"]),
        Index(value = ["is_hidden"]),
    ],
)
data class QuestionEntity(
    @PrimaryKey val id: String,
    val type: String,
    @ColumnInfo(name = "category_id") val categoryId: String,
    val difficulty: Int,
    val stem: String,
    val options: String? = null,
    @ColumnInfo(name = "answer_mode") val answerMode: String? = null,
    val answer: String? = null,
    @ColumnInfo(name = "reference_answer") val referenceAnswer: String? = null,
    @ColumnInfo(name = "key_points") val keyPoints: String? = null,
    val explanation: String? = null,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    val source: String = "BUILTIN",
    @ColumnInfo(name = "content_version") val contentVersion: Int = 1,
    @ColumnInfo(name = "is_modified") val isModified: Int = 0,
    @ColumnInfo(name = "is_hidden") val isHidden: Int = 0,
    @ColumnInfo(name = "review_status") val reviewStatus: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = 0L,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0L,
)

@Entity(
    tableName = "tag",
    indices = [Index(value = ["name"], unique = true)],
)
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
)

@Entity(
    tableName = "question_tag",
    primaryKeys = ["question_id", "tag_id"],
    indices = [Index(value = ["tag_id"])],
)
data class QuestionTagEntity(
    @ColumnInfo(name = "question_id") val questionId: String,
    @ColumnInfo(name = "tag_id") val tagId: Long,
)

@Entity(
    tableName = "attempt",
    indices = [
        Index(value = ["question_id"]),
        Index(value = ["logical_day"]),
    ],
)
data class AttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "question_id") val questionId: String,
    @ColumnInfo(name = "session_id") val sessionId: String? = null,
    @ColumnInfo(name = "user_answer") val userAnswer: String? = null,
    @ColumnInfo(name = "is_correct") val isCorrect: Int? = null,
    @ColumnInfo(name = "choice_result") val choiceResult: String? = null,
    @ColumnInfo(name = "self_rating") val selfRating: Int,
    @ColumnInfo(name = "duration_ms") val durationMs: Long = 0L,
    @ColumnInfo(name = "logical_day") val logicalDay: Long,
    @ColumnInfo(name = "answered_at") val answeredAt: Long,
)

@Entity(
    tableName = "review_state",
    indices = [Index(value = ["due_day"])],
)
data class ReviewStateEntity(
    @PrimaryKey @ColumnInfo(name = "question_id") val questionId: String,
    val repetitions: Int = 0,
    @ColumnInfo(name = "ease_factor") val easeFactor: Double = 2.5,
    @ColumnInfo(name = "interval_days") val intervalDays: Int = 0,
    @ColumnInfo(name = "due_day") val dueDay: Long = 0L,
    val lapses: Int = 0,
    @ColumnInfo(name = "last_reviewed_at") val lastReviewedAt: Long = 0L,
)

@Entity(tableName = "wrong_book")
data class WrongBookEntity(
    @PrimaryKey @ColumnInfo(name = "question_id") val questionId: String,
    @ColumnInfo(name = "wrong_count") val wrongCount: Int = 1,
    @ColumnInfo(name = "consecutive_correct") val consecutiveCorrect: Int = 0,
    @ColumnInfo(name = "last_wrong_at") val lastWrongAt: Long = 0L,
    @ColumnInfo(name = "added_at") val addedAt: Long = 0L,
)

@Entity(tableName = "favorite")
data class FavoriteEntity(
    @PrimaryKey @ColumnInfo(name = "question_id") val questionId: String,
    @ColumnInfo(name = "created_at") val createdAt: Long = 0L,
)

@Entity(tableName = "note")
data class NoteEntity(
    @PrimaryKey @ColumnInfo(name = "question_id") val questionId: String,
    val content: String,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0L,
)

@Entity(tableName = "practice_session")
data class PracticeSessionEntity(
    @PrimaryKey val id: String,
    val mode: String,
    val filter: String = "{}",
    @ColumnInfo(name = "question_ids") val questionIds: String = "[]",
    @ColumnInfo(name = "current_index") val currentIndex: Int = 0,
    val status: String = "IN_PROGRESS",
    @ColumnInfo(name = "started_at") val startedAt: Long = 0L,
    @ColumnInfo(name = "finished_at") val finishedAt: Long? = null,
)

@Entity(
    tableName = "ai_grading",
    indices = [Index(value = ["question_id"])],
)
data class AiGradingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "question_id") val questionId: String,
    @ColumnInfo(name = "attempt_id") val attemptId: Long? = null,
    @ColumnInfo(name = "user_answer") val userAnswer: String,
    val score: Int,
    val result: String,
    val model: String,
    @ColumnInfo(name = "created_at") val createdAt: Long = 0L,
)
