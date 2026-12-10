package com.godrill.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.godrill.app.core.database.entity.AiGradingEntity
import com.godrill.app.core.database.entity.AttemptEntity
import com.godrill.app.core.database.entity.CategoryEntity
import com.godrill.app.core.database.entity.FavoriteEntity
import com.godrill.app.core.database.entity.NoteEntity
import com.godrill.app.core.database.entity.PracticeSessionEntity
import com.godrill.app.core.database.entity.QuestionEntity
import com.godrill.app.core.database.entity.QuestionTagEntity
import com.godrill.app.core.database.entity.ReviewStateEntity
import com.godrill.app.core.database.entity.TagEntity
import com.godrill.app.core.database.entity.WrongBookEntity
import kotlinx.coroutines.flow.Flow

data class DayCount(
    val logicalDay: Long,
    val count: Int,
)

@Dao
interface CategoryDao {
    @Query("SELECT * FROM category ORDER BY sort_order ASC, name ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM category ORDER BY sort_order ASC, name ASC")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT * FROM category WHERE id = :id")
    suspend fun getById(id: String): CategoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(categories: List<CategoryEntity>)

    @Query("DELETE FROM category WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM category")
    suspend fun deleteAll()
}

@Dao
interface QuestionDao {
    @Query("SELECT * FROM question WHERE is_hidden = 0 AND review_status IS NULL ORDER BY sort_order ASC, id ASC")
    fun observeVisible(): Flow<List<QuestionEntity>>

    @Query("SELECT * FROM question WHERE is_hidden = 1 AND review_status IS NULL ORDER BY updated_at DESC")
    fun observeHidden(): Flow<List<QuestionEntity>>

    @Query("SELECT * FROM question WHERE review_status = 'PENDING_REVIEW' AND is_hidden = 0 ORDER BY updated_at DESC")
    fun observePendingReview(): Flow<List<QuestionEntity>>

    @Query("SELECT * FROM question ORDER BY sort_order ASC, id ASC")
    suspend fun getAll(): List<QuestionEntity>

    @Query("SELECT * FROM question WHERE id = :id")
    suspend fun getById(id: String): QuestionEntity?

    @Query("SELECT * FROM question WHERE id = :id")
    fun observeById(id: String): Flow<QuestionEntity?>

    @Query("SELECT * FROM question WHERE id IN (:ids) AND is_hidden = 0 AND review_status IS NULL")
    suspend fun getVisibleByIds(ids: List<String>): List<QuestionEntity>

    @Query("SELECT * FROM question WHERE category_id IN (:categoryIds) AND is_hidden = 0 AND review_status IS NULL ORDER BY sort_order ASC, id ASC")
    suspend fun getVisibleByCategories(categoryIds: List<String>): List<QuestionEntity>

    @Query("SELECT COUNT(*) FROM question WHERE category_id = :categoryId AND review_status IS NULL")
    suspend fun countByCategory(categoryId: String): Int

    @Query(
        """
        SELECT DISTINCT q.* FROM question q
        LEFT JOIN question_tag qt ON q.id = qt.question_id
        LEFT JOIN tag t ON qt.tag_id = t.id
        LEFT JOIN note n ON q.id = n.question_id
        WHERE q.is_hidden = 0 AND q.review_status IS NULL AND (
            q.stem LIKE '%' || :keyword || '%'
            OR q.reference_answer LIKE '%' || :keyword || '%'
            OR q.explanation LIKE '%' || :keyword || '%'
            OR t.name LIKE '%' || :keyword || '%'
            OR n.content LIKE '%' || :keyword || '%'
        )
        ORDER BY q.sort_order ASC, q.id ASC
        """
    )
    suspend fun search(keyword: String): List<QuestionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(question: QuestionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(questions: List<QuestionEntity>)

    @Query("UPDATE question SET is_hidden = :hidden, updated_at = :updatedAt WHERE id = :id")
    suspend fun setHidden(id: String, hidden: Int, updatedAt: Long)

    @Query("UPDATE question SET review_status = NULL, updated_at = :updatedAt WHERE id = :id")
    suspend fun clearReviewStatus(id: String, updatedAt: Long)

    @Query("DELETE FROM question WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM question")
    suspend fun deleteAll()
}

@Dao
interface TagDao {
    @Query("SELECT * FROM tag")
    suspend fun getAllTags(): List<TagEntity>

    @Query("SELECT * FROM question_tag")
    suspend fun getAllQuestionTags(): List<QuestionTagEntity>

    @Query("SELECT * FROM tag WHERE name = :name LIMIT 1")
    suspend fun findByName(name: String): TagEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTag(tag: TagEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQuestionTags(links: List<QuestionTagEntity>)

    @Query("SELECT t.name FROM tag t INNER JOIN question_tag qt ON t.id = qt.tag_id WHERE qt.question_id = :questionId")
    suspend fun getTagNamesForQuestion(questionId: String): List<String>

    @Query("DELETE FROM question_tag WHERE question_id = :questionId")
    suspend fun deleteLinksForQuestion(questionId: String)

    @Query("DELETE FROM question_tag")
    suspend fun deleteAllLinks()

    @Query("DELETE FROM tag")
    suspend fun deleteAllTags()
}

@Dao
interface AttemptDao {
    @Query("SELECT * FROM attempt ORDER BY answered_at DESC")
    suspend fun getAll(): List<AttemptEntity>

    @Query("SELECT * FROM attempt WHERE question_id = :questionId ORDER BY answered_at DESC")
    fun observeByQuestion(questionId: String): Flow<List<AttemptEntity>>

    @Query("SELECT * FROM attempt WHERE session_id = :sessionId ORDER BY answered_at ASC")
    suspend fun getBySession(sessionId: String): List<AttemptEntity>

    @Query("SELECT COUNT(*) FROM attempt WHERE question_id = :questionId AND logical_day = :logicalDay")
    suspend fun countForQuestionOnDay(questionId: String, logicalDay: Long): Int

    @Query(
        """
        SELECT COUNT(DISTINCT a.question_id) FROM attempt a
        INNER JOIN practice_session s ON a.session_id = s.id
        WHERE s.mode = 'DAILY_REVIEW' AND a.logical_day = :logicalDay
        """
    )
    fun observeDailyReviewedCount(logicalDay: Long): Flow<Int>

    @Query(
        """
        SELECT COUNT(DISTINCT a.question_id) FROM attempt a
        INNER JOIN practice_session s ON a.session_id = s.id
        WHERE s.mode = 'DAILY_REVIEW' AND a.logical_day = :logicalDay
        """
    )
    suspend fun getDailyReviewedCount(logicalDay: Long): Int

    @Query("SELECT logical_day AS logicalDay, COUNT(*) AS count FROM attempt GROUP BY logical_day ORDER BY logical_day ASC")
    fun observeDailyCounts(): Flow<List<DayCount>>

    @Query("SELECT COUNT(*) FROM attempt")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM attempt WHERE logical_day = :logicalDay")
    fun observeCountOnDay(logicalDay: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM attempt WHERE is_correct IS NOT NULL")
    fun observeObjectiveTotal(): Flow<Int>

    @Query("SELECT COUNT(*) FROM attempt WHERE is_correct = 1")
    fun observeObjectiveCorrect(): Flow<Int>

    @Query("SELECT DISTINCT question_id FROM attempt")
    fun observeAttemptedQuestionIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(attempt: AttemptEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(attempts: List<AttemptEntity>)

    @Query("DELETE FROM attempt WHERE question_id = :questionId")
    suspend fun deleteByQuestion(questionId: String)

    @Query("DELETE FROM attempt")
    suspend fun deleteAll()
}

@Dao
interface ReviewStateDao {
    @Query("SELECT * FROM review_state")
    fun observeAll(): Flow<List<ReviewStateEntity>>

    @Query("SELECT * FROM review_state")
    suspend fun getAll(): List<ReviewStateEntity>

    @Query("SELECT * FROM review_state WHERE question_id = :questionId")
    suspend fun getByQuestion(questionId: String): ReviewStateEntity?

    @Query("SELECT * FROM review_state WHERE question_id = :questionId")
    fun observeByQuestion(questionId: String): Flow<ReviewStateEntity?>

    @Query(
        """
        SELECT r.question_id FROM review_state r
        INNER JOIN question q ON r.question_id = q.id
        WHERE r.due_day <= :today AND q.is_hidden = 0
        ORDER BY r.due_day ASC, r.ease_factor ASC
        LIMIT :limit
        """
    )
    suspend fun getDueQuestionIds(today: Long, limit: Int): List<String>

    @Query(
        """
        SELECT COUNT(*) FROM review_state r
        INNER JOIN question q ON r.question_id = q.id
        WHERE r.due_day <= :today AND q.is_hidden = 0
        """
    )
    fun observeDueCount(today: Long): Flow<Int>

    @Query(
        """
        SELECT COUNT(*) FROM review_state r
        INNER JOIN question q ON r.question_id = q.id
        WHERE r.due_day <= :today AND q.is_hidden = 0
        """
    )
    suspend fun getDueCount(today: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: ReviewStateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(states: List<ReviewStateEntity>)

    @Query("DELETE FROM review_state WHERE question_id = :questionId")
    suspend fun deleteByQuestion(questionId: String)

    @Query("DELETE FROM review_state")
    suspend fun deleteAll()
}

@Dao
interface WrongBookDao {
    @Query(
        """
        SELECT w.* FROM wrong_book w
        INNER JOIN question q ON w.question_id = q.id
        WHERE q.is_hidden = 0
        ORDER BY w.last_wrong_at DESC
        """
    )
    fun observeVisible(): Flow<List<WrongBookEntity>>

    @Query("SELECT * FROM wrong_book")
    suspend fun getAll(): List<WrongBookEntity>

    @Query("SELECT * FROM wrong_book WHERE question_id = :questionId")
    suspend fun getByQuestion(questionId: String): WrongBookEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: WrongBookEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<WrongBookEntity>)

    @Query("DELETE FROM wrong_book WHERE question_id = :questionId")
    suspend fun deleteByQuestion(questionId: String)

    @Query("DELETE FROM wrong_book")
    suspend fun deleteAll()
}

@Dao
interface FavoriteDao {
    @Query(
        """
        SELECT f.* FROM favorite f
        INNER JOIN question q ON f.question_id = q.id
        WHERE q.is_hidden = 0
        ORDER BY f.created_at DESC
        """
    )
    fun observeVisible(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorite")
    suspend fun getAll(): List<FavoriteEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM favorite WHERE question_id = :questionId)")
    fun observeIsFavorite(questionId: String): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM favorite WHERE question_id = :questionId)")
    suspend fun isFavorite(questionId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: FavoriteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<FavoriteEntity>)

    @Query("DELETE FROM favorite WHERE question_id = :questionId")
    suspend fun deleteByQuestion(questionId: String)

    @Query("DELETE FROM favorite")
    suspend fun deleteAll()
}

@Dao
interface NoteDao {
    @Query(
        """
        SELECT n.* FROM note n
        INNER JOIN question q ON n.question_id = q.id
        WHERE q.is_hidden = 0
        ORDER BY n.updated_at DESC
        """
    )
    fun observeVisible(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM note")
    suspend fun getAll(): List<NoteEntity>

    @Query("SELECT * FROM note WHERE question_id = :questionId")
    fun observeByQuestion(questionId: String): Flow<NoteEntity?>

    @Query("SELECT * FROM note WHERE question_id = :questionId")
    suspend fun getByQuestion(questionId: String): NoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: NoteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(notes: List<NoteEntity>)

    @Query("DELETE FROM note WHERE question_id = :questionId")
    suspend fun deleteByQuestion(questionId: String)

    @Query("DELETE FROM note")
    suspend fun deleteAll()
}

@Dao
interface PracticeSessionDao {
    @Query("SELECT * FROM practice_session WHERE status = 'IN_PROGRESS' ORDER BY started_at DESC LIMIT 1")
    fun observeActive(): Flow<PracticeSessionEntity?>

    @Query("SELECT * FROM practice_session WHERE status = 'IN_PROGRESS'")
    suspend fun getAllActive(): List<PracticeSessionEntity>

    @Query("SELECT * FROM practice_session WHERE id = :id")
    suspend fun getById(id: String): PracticeSessionEntity?

    @Query("SELECT * FROM practice_session")
    suspend fun getAll(): List<PracticeSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: PracticeSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(sessions: List<PracticeSessionEntity>)

    @Update
    suspend fun update(session: PracticeSessionEntity)

    @Query("UPDATE practice_session SET status = 'ABANDONED', finished_at = :now WHERE status = 'IN_PROGRESS'")
    suspend fun abandonAllActive(now: Long)

    @Query("DELETE FROM practice_session")
    suspend fun deleteAll()
}

@Dao
interface AiGradingDao {
    @Query("SELECT * FROM ai_grading WHERE question_id = :questionId ORDER BY created_at DESC")
    fun observeByQuestion(questionId: String): Flow<List<AiGradingEntity>>

    @Query("SELECT * FROM ai_grading WHERE id = :id")
    suspend fun getById(id: Long): AiGradingEntity?

    @Query("SELECT * FROM ai_grading")
    suspend fun getAll(): List<AiGradingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AiGradingEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<AiGradingEntity>)

    @Query("DELETE FROM ai_grading WHERE question_id = :questionId")
    suspend fun deleteByQuestion(questionId: String)

    @Query("DELETE FROM ai_grading")
    suspend fun deleteAll()
}
