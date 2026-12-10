package com.godrill.app.data.backup

import android.content.Context
import androidx.room.withTransaction
import com.godrill.app.core.database.GoDrillDatabase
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
import com.godrill.app.core.datastore.AppSettings
import com.godrill.app.core.datastore.SettingsDataSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class FullBackupDto(
    val backupFormatVersion: Int = CURRENT_FORMAT_VERSION,
    val exportedAt: Long,
    val settings: AppSettings,
    val categories: List<BackupCategory>,
    val questions: List<BackupQuestion>,
    val tags: List<BackupTag>,
    val questionTags: List<BackupQuestionTag>,
    val attempts: List<BackupAttempt>,
    val reviewStates: List<BackupReviewState>,
    val wrongBook: List<BackupWrongBook>,
    val favorites: List<BackupFavorite>,
    val notes: List<BackupNote>,
    val sessions: List<BackupSession>,
    val aiGradings: List<BackupAiGrading>,
) {
    companion object {
        const val CURRENT_FORMAT_VERSION = 1
    }
}

@Serializable data class BackupCategory(val id: String, val parentId: String? = null, val name: String, val sortOrder: Int, val source: String, val isModified: Int)
@Serializable data class BackupQuestion(val id: String, val type: String, val categoryId: String, val difficulty: Int, val stem: String, val options: String? = null, val answerMode: String? = null, val answer: String? = null, val referenceAnswer: String? = null, val keyPoints: String? = null, val explanation: String? = null, val sortOrder: Int, val source: String, val contentVersion: Int, val isModified: Int, val isHidden: Int, val reviewStatus: String? = null, val createdAt: Long, val updatedAt: Long)
@Serializable data class BackupTag(val id: Long, val name: String)
@Serializable data class BackupQuestionTag(val questionId: String, val tagId: Long)
@Serializable data class BackupAttempt(val id: Long, val questionId: String, val sessionId: String? = null, val userAnswer: String? = null, val isCorrect: Int? = null, val choiceResult: String? = null, val selfRating: Int, val durationMs: Long, val logicalDay: Long, val answeredAt: Long)
@Serializable data class BackupReviewState(val questionId: String, val repetitions: Int, val easeFactor: Double, val intervalDays: Int, val dueDay: Long, val lapses: Int, val lastReviewedAt: Long)
@Serializable data class BackupWrongBook(val questionId: String, val wrongCount: Int, val consecutiveCorrect: Int, val lastWrongAt: Long, val addedAt: Long)
@Serializable data class BackupFavorite(val questionId: String, val createdAt: Long)
@Serializable data class BackupNote(val questionId: String, val content: String, val updatedAt: Long)
@Serializable data class BackupSession(val id: String, val mode: String, val filter: String, val questionIds: String, val currentIndex: Int, val status: String, val startedAt: Long, val finishedAt: Long? = null)
@Serializable data class BackupAiGrading(val id: Long, val questionId: String, val attemptId: Long? = null, val userAnswer: String, val score: Int, val result: String, val model: String, val createdAt: Long)

/**
 * 全量备份与恢复（FR-DATA-06 / 07 / 08）：
 * - 不包含 API Key
 * - 恢复前自动备份当前数据到私有目录（保留最近 3 份）
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: GoDrillDatabase,
    private val settingsDataSource: SettingsDataSource,
    private val json: Json,
) {
    private val autoBackupDir: File
        get() = File(context.filesDir, "auto_backups").apply { mkdirs() }

    fun suggestedFileName(): String {
        val ts = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        return "godrill-backup-$ts.json"
    }

    suspend fun exportBackupJson(): String {
        val dto = FullBackupDto(
            backupFormatVersion = FullBackupDto.CURRENT_FORMAT_VERSION,
            exportedAt = System.currentTimeMillis(),
            settings = settingsDataSource.getSettings(),
            categories = db.categoryDao().getAll().map { BackupCategory(it.id, it.parentId, it.name, it.sortOrder, it.source, it.isModified) },
            questions = db.questionDao().getAll().map { BackupQuestion(it.id, it.type, it.categoryId, it.difficulty, it.stem, it.options, it.answerMode, it.answer, it.referenceAnswer, it.keyPoints, it.explanation, it.sortOrder, it.source, it.contentVersion, it.isModified, it.isHidden, it.reviewStatus, it.createdAt, it.updatedAt) },
            tags = db.tagDao().getAllTags().map { BackupTag(it.id, it.name) },
            questionTags = db.tagDao().getAllQuestionTags().map { BackupQuestionTag(it.questionId, it.tagId) },
            attempts = db.attemptDao().getAll().map { BackupAttempt(it.id, it.questionId, it.sessionId, it.userAnswer, it.isCorrect, it.choiceResult, it.selfRating, it.durationMs, it.logicalDay, it.answeredAt) },
            reviewStates = db.reviewStateDao().getAll().map { BackupReviewState(it.questionId, it.repetitions, it.easeFactor, it.intervalDays, it.dueDay, it.lapses, it.lastReviewedAt) },
            wrongBook = db.wrongBookDao().getAll().map { BackupWrongBook(it.questionId, it.wrongCount, it.consecutiveCorrect, it.lastWrongAt, it.addedAt) },
            favorites = db.favoriteDao().getAll().map { BackupFavorite(it.questionId, it.createdAt) },
            notes = db.noteDao().getAll().map { BackupNote(it.questionId, it.content, it.updatedAt) },
            sessions = db.practiceSessionDao().getAll().map { BackupSession(it.id, it.mode, it.filter, it.questionIds, it.currentIndex, it.status, it.startedAt, it.finishedAt) },
            aiGradings = db.aiGradingDao().getAll().map { BackupAiGrading(it.id, it.questionId, it.attemptId, it.userAnswer, it.score, it.result, it.model, it.createdAt) },
        )
        return json.encodeToString(dto)
    }

    suspend fun restoreFromJson(rawJson: String, createAutoBackup: Boolean = true): Result<Unit> {
        val dto = runCatching { json.decodeFromString<FullBackupDto>(rawJson) }
            .getOrElse { return Result.failure(IllegalArgumentException("备份文件解析失败：${it.message}")) }

        if (dto.backupFormatVersion != FullBackupDto.CURRENT_FORMAT_VERSION) {
            return Result.failure(IllegalArgumentException("备份格式版本（${dto.backupFormatVersion}）不兼容"))
        }

        if (createAutoBackup) {
            saveAutoBackup()
        }

        return runCatching {
            db.withTransaction {
                db.aiGradingDao().deleteAll()
                db.practiceSessionDao().deleteAll()
                db.noteDao().deleteAll()
                db.favoriteDao().deleteAll()
                db.wrongBookDao().deleteAll()
                db.reviewStateDao().deleteAll()
                db.attemptDao().deleteAll()
                db.tagDao().deleteAllLinks()
                db.tagDao().deleteAllTags()
                db.questionDao().deleteAll()
                db.categoryDao().deleteAll()

                db.categoryDao().upsertAll(dto.categories.map { CategoryEntity(it.id, it.parentId, it.name, it.sortOrder, it.source, it.isModified) })
                db.questionDao().upsertAll(dto.questions.map { QuestionEntity(it.id, it.type, it.categoryId, it.difficulty, it.stem, it.options, it.answerMode, it.answer, it.referenceAnswer, it.keyPoints, it.explanation, it.sortOrder, it.source, it.contentVersion, it.isModified, it.isHidden, it.reviewStatus, it.createdAt, it.updatedAt) })
                dto.tags.forEach { db.tagDao().insertTag(TagEntity(it.id, it.name)) }
                db.tagDao().insertQuestionTags(dto.questionTags.map { QuestionTagEntity(it.questionId, it.tagId) })
                db.attemptDao().insertAll(dto.attempts.map { AttemptEntity(it.id, it.questionId, it.sessionId, it.userAnswer, it.isCorrect, it.choiceResult, it.selfRating, it.durationMs, it.logicalDay, it.answeredAt) })
                db.reviewStateDao().upsertAll(dto.reviewStates.map { ReviewStateEntity(it.questionId, it.repetitions, it.easeFactor, it.intervalDays, it.dueDay, it.lapses, it.lastReviewedAt) })
                db.wrongBookDao().upsertAll(dto.wrongBook.map { WrongBookEntity(it.questionId, it.wrongCount, it.consecutiveCorrect, it.lastWrongAt, it.addedAt) })
                db.favoriteDao().upsertAll(dto.favorites.map { FavoriteEntity(it.questionId, it.createdAt) })
                db.noteDao().upsertAll(dto.notes.map { NoteEntity(it.questionId, it.content, it.updatedAt) })
                db.practiceSessionDao().upsertAll(dto.sessions.map { PracticeSessionEntity(it.id, it.mode, it.filter, it.questionIds, it.currentIndex, it.status, it.startedAt, it.finishedAt) })
                db.aiGradingDao().insertAll(dto.aiGradings.map { AiGradingEntity(it.id, it.questionId, it.attemptId, it.userAnswer, it.score, it.result, it.model, it.createdAt) })
            }
            settingsDataSource.restoreFromBackup(dto.settings)
        }
    }

    fun listAutoBackups(): List<File> =
        autoBackupDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()

    private suspend fun saveAutoBackup() {
        val content = exportBackupJson()
        val file = File(autoBackupDir, "auto-${System.currentTimeMillis()}.json")
        file.writeText(content)
        val all = listAutoBackups()
        if (all.size > MAX_AUTO_BACKUPS) {
            all.drop(MAX_AUTO_BACKUPS).forEach { it.delete() }
        }
    }

    companion object {
        private const val MAX_AUTO_BACKUPS = 3
    }
}
