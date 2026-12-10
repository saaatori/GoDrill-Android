package com.godrill.app.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.godrill.app.core.database.dao.AiChatDao
import com.godrill.app.core.database.dao.AiGradingDao
import com.godrill.app.core.database.dao.AttemptDao
import com.godrill.app.core.database.dao.CategoryDao
import com.godrill.app.core.database.dao.ExamDao
import com.godrill.app.core.database.dao.FavoriteDao
import com.godrill.app.core.database.dao.NoteDao
import com.godrill.app.core.database.dao.PracticeSessionDao
import com.godrill.app.core.database.dao.QuestionDao
import com.godrill.app.core.database.dao.ReviewStateDao
import com.godrill.app.core.database.dao.TagDao
import com.godrill.app.core.database.dao.WrongBookDao
import com.godrill.app.core.database.entity.AiChatMessageEntity
import com.godrill.app.core.database.entity.AiGradingEntity
import com.godrill.app.core.database.entity.AttemptEntity
import com.godrill.app.core.database.entity.CategoryEntity
import com.godrill.app.core.database.entity.ExamAnswerEntity
import com.godrill.app.core.database.entity.ExamEntity
import com.godrill.app.core.database.entity.FavoriteEntity
import com.godrill.app.core.database.entity.NoteEntity
import com.godrill.app.core.database.entity.PracticeSessionEntity
import com.godrill.app.core.database.entity.QuestionEntity
import com.godrill.app.core.database.entity.QuestionTagEntity
import com.godrill.app.core.database.entity.ReviewStateEntity
import com.godrill.app.core.database.entity.TagEntity
import com.godrill.app.core.database.entity.WrongBookEntity

@Database(
    entities = [
        CategoryEntity::class,
        QuestionEntity::class,
        TagEntity::class,
        QuestionTagEntity::class,
        AttemptEntity::class,
        ReviewStateEntity::class,
        WrongBookEntity::class,
        FavoriteEntity::class,
        NoteEntity::class,
        PracticeSessionEntity::class,
        AiGradingEntity::class,
        ExamEntity::class,
        ExamAnswerEntity::class,
        AiChatMessageEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class GoDrillDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun questionDao(): QuestionDao
    abstract fun tagDao(): TagDao
    abstract fun attemptDao(): AttemptDao
    abstract fun reviewStateDao(): ReviewStateDao
    abstract fun wrongBookDao(): WrongBookDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun noteDao(): NoteDao
    abstract fun practiceSessionDao(): PracticeSessionDao
    abstract fun aiGradingDao(): AiGradingDao
    abstract fun examDao(): ExamDao
    abstract fun aiChatDao(): AiChatDao
}
