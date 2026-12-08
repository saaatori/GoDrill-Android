package com.godrill.app.core.di

import android.content.Context
import androidx.room.Room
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
            .build()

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
