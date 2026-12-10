package com.godrill.app.core.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.godrill.app.core.database.GoDrillDatabase
import com.godrill.app.domain.review.ReviewScheduler
import com.godrill.app.domain.review.Sm2Scheduler
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.time.Clock
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
        isLenient = true
    }

    @Provides
    @Singleton
    fun provideClock(): Clock = Clock.systemDefaultZone()

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): GoDrillDatabase =
        Room.databaseBuilder(context, GoDrillDatabase::class.java, "godrill.db")
            .addMigrations(MIGRATION_1_2)
            .build()

    /**
     * v1 → v2：新增 exam / exam_answer / ai_chat_message 三张表，
     * question 增加 review_status 列（AI 出题待审核状态）。不改动任何既有数据。
     */
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `exam` (
                    `id` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `question_ids` TEXT NOT NULL,
                    `duration_limit_sec` INTEGER NOT NULL,
                    `started_at` INTEGER NOT NULL,
                    `finished_at` INTEGER,
                    `status` TEXT NOT NULL,
                    `total_count` INTEGER NOT NULL,
                    `correct_count` INTEGER NOT NULL,
                    `score` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_exam_status` ON `exam` (`status`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `exam_answer` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `exam_id` TEXT NOT NULL,
                    `question_id` TEXT NOT NULL,
                    `user_answer` TEXT NOT NULL,
                    `duration_ms` INTEGER NOT NULL,
                    `answered_at` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_exam_answer_exam_id_question_id` " +
                    "ON `exam_answer` (`exam_id`, `question_id`)"
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ai_chat_message` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `question_id` TEXT NOT NULL,
                    `role` TEXT NOT NULL,
                    `content` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_chat_message_question_id` ON `ai_chat_message` (`question_id`)")

            db.execSQL("ALTER TABLE `question` ADD COLUMN `review_status` TEXT")
        }
    }

    @Provides
    fun provideCategoryDao(db: GoDrillDatabase) = db.categoryDao()

    @Provides
    fun provideQuestionDao(db: GoDrillDatabase) = db.questionDao()

    @Provides
    fun provideTagDao(db: GoDrillDatabase) = db.tagDao()

    @Provides
    fun provideAttemptDao(db: GoDrillDatabase) = db.attemptDao()

    @Provides
    fun provideReviewStateDao(db: GoDrillDatabase) = db.reviewStateDao()

    @Provides
    fun provideWrongBookDao(db: GoDrillDatabase) = db.wrongBookDao()

    @Provides
    fun provideFavoriteDao(db: GoDrillDatabase) = db.favoriteDao()

    @Provides
    fun provideNoteDao(db: GoDrillDatabase) = db.noteDao()

    @Provides
    fun providePracticeSessionDao(db: GoDrillDatabase) = db.practiceSessionDao()

    @Provides
    fun provideAiGradingDao(db: GoDrillDatabase) = db.aiGradingDao()

    @Provides
    fun provideExamDao(db: GoDrillDatabase) = db.examDao()

    @Provides
    fun provideAiChatDao(db: GoDrillDatabase) = db.aiChatDao()

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class SchedulerModule {
    @Binds
    @Singleton
    abstract fun bindReviewScheduler(impl: Sm2Scheduler): ReviewScheduler
}
