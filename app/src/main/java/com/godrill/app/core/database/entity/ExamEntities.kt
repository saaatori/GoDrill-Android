package com.godrill.app.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "exam", indices = [Index(value = ["status"])])
data class ExamEntity(
    @PrimaryKey val id: String,
    val title: String,
    @ColumnInfo(name = "question_ids") val questionIds: String = "[]",
    @ColumnInfo(name = "duration_limit_sec") val durationLimitSec: Int,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "finished_at") val finishedAt: Long? = null,
    val status: String = "IN_PROGRESS",
    @ColumnInfo(name = "total_count") val totalCount: Int = 0,
    @ColumnInfo(name = "correct_count") val correctCount: Int = 0,
    val score: Int = 0,
)

@Entity(
    tableName = "exam_answer",
    indices = [Index(value = ["exam_id", "question_id"], unique = true)],
)
data class ExamAnswerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "exam_id") val examId: String,
    @ColumnInfo(name = "question_id") val questionId: String,
    @ColumnInfo(name = "user_answer") val userAnswer: String,
    @ColumnInfo(name = "duration_ms") val durationMs: Long = 0L,
    @ColumnInfo(name = "answered_at") val answeredAt: Long,
)

@Entity(tableName = "ai_chat_message", indices = [Index(value = ["question_id"])])
data class AiChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "question_id") val questionId: String,
    val role: String,
    val content: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)
