package com.godrill.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.godrill.app.core.database.entity.AiChatMessageEntity
import com.godrill.app.core.database.entity.ExamAnswerEntity
import com.godrill.app.core.database.entity.ExamEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ExamDao {
    @Query("SELECT * FROM exam WHERE status != 'ABANDONED' ORDER BY COALESCE(finished_at, started_at) DESC")
    fun observeHistory(): Flow<List<ExamEntity>>

    @Query("SELECT * FROM exam WHERE status = 'IN_PROGRESS' ORDER BY started_at DESC LIMIT 1")
    fun observeActive(): Flow<ExamEntity?>

    @Query("SELECT * FROM exam WHERE status = 'IN_PROGRESS' ORDER BY started_at DESC LIMIT 1")
    suspend fun getActive(): ExamEntity?

    @Query("SELECT * FROM exam WHERE id = :id")
    suspend fun getById(id: String): ExamEntity?

    @Query("SELECT * FROM exam WHERE id = :id")
    fun observeById(id: String): Flow<ExamEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(exam: ExamEntity)

    @Query("UPDATE exam SET status = :status, finished_at = :finishedAt WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, finishedAt: Long?)

    @Query("UPDATE exam SET correct_count = :correctCount, score = :score, status = 'FINISHED', finished_at = :finishedAt WHERE id = :id")
    suspend fun finishExam(id: String, correctCount: Int, score: Int, finishedAt: Long)

    @Query("SELECT * FROM exam_answer WHERE exam_id = :examId")
    suspend fun getAnswers(examId: String): List<ExamAnswerEntity>

    @Query("SELECT * FROM exam_answer WHERE exam_id = :examId")
    fun observeAnswers(examId: String): Flow<List<ExamAnswerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnswer(answer: ExamAnswerEntity)

    @Query("DELETE FROM exam_answer WHERE exam_id = :examId AND question_id = :questionId")
    suspend fun deleteAnswer(examId: String, questionId: String)
}

@Dao
interface AiChatDao {
    @Query("SELECT * FROM ai_chat_message WHERE question_id = :questionId ORDER BY created_at ASC, id ASC")
    fun observeByQuestion(questionId: String): Flow<List<AiChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: AiChatMessageEntity): Long

    @Query("DELETE FROM ai_chat_message WHERE question_id = :questionId")
    suspend fun deleteByQuestion(questionId: String)
}
