package com.godrill.app.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

enum class TopLevelTab(val label: String) {
    HOME("首页"),
    BANK("题库"),
    NOTEBOOK("本子"),
    ME("我的"),
}

sealed interface AppRoute : NavKey {
    @Serializable data object Home : AppRoute
    @Serializable data object Bank : AppRoute
    @Serializable data object Notebook : AppRoute
    @Serializable data object Me : AppRoute

    @Serializable data class CategoryQuestions(val categoryId: String, val categoryName: String) : AppRoute
    @Serializable data object CategoryManager : AppRoute
    @Serializable data object RandomFilter : AppRoute
    @Serializable data object Search : AppRoute

    @Serializable data class Practice(val sessionId: String) : AppRoute
    @Serializable data class Summary(val sessionId: String) : AppRoute
    @Serializable data class QuestionDetail(val questionId: String) : AppRoute
    @Serializable data class QuestionEditor(val questionId: String? = null) : AppRoute
    @Serializable data class NoteEditor(val questionId: String) : AppRoute
    @Serializable data class AiGrading(val gradingId: Long) : AppRoute

    @Serializable data object Stats : AppRoute
    @Serializable data object AiConfig : AppRoute
    @Serializable data object AiGenerate : AppRoute
    @Serializable data class AiChat(val questionId: String) : AppRoute
    @Serializable data object ExamHome : AppRoute
    @Serializable data object ExamSetup : AppRoute
    @Serializable data class ExamTaking(val examId: String) : AppRoute
    @Serializable data class ExamResult(val examId: String) : AppRoute
    @Serializable data object BackupRestore : AppRoute
    @Serializable data object BankImportExport : AppRoute
    @Serializable data object HiddenQuestions : AppRoute
    @Serializable data object Settings : AppRoute
    @Serializable data object About : AppRoute
}
