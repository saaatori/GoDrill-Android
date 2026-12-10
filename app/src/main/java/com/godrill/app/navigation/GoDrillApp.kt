package com.godrill.app.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import com.godrill.app.feature.aigrading.AiChatScreen
import com.godrill.app.feature.aigrading.AiGradingScreen
import com.godrill.app.feature.aigenerate.AiGenerateScreen
import com.godrill.app.feature.bank.BankScreen
import com.godrill.app.feature.bank.CategoryManagerScreen
import com.godrill.app.feature.bank.CategoryQuestionsScreen
import com.godrill.app.feature.bank.RandomFilterScreen
import com.godrill.app.feature.exam.ExamHomeScreen
import com.godrill.app.feature.exam.ExamResultScreen
import com.godrill.app.feature.exam.ExamSetupScreen
import com.godrill.app.feature.exam.ExamTakingScreen
import com.godrill.app.feature.home.HomeScreen
import com.godrill.app.feature.notebook.NotebookScreen
import com.godrill.app.feature.practice.PracticeScreen
import com.godrill.app.feature.practice.SummaryScreen
import com.godrill.app.feature.question.NoteEditorScreen
import com.godrill.app.feature.question.QuestionDetailScreen
import com.godrill.app.feature.question.QuestionEditorScreen
import com.godrill.app.feature.search.SearchScreen
import com.godrill.app.feature.settings.AboutScreen
import com.godrill.app.feature.settings.AiConfigScreen
import com.godrill.app.feature.settings.BackupRestoreScreen
import com.godrill.app.feature.settings.BankImportExportScreen
import com.godrill.app.feature.settings.HiddenQuestionsScreen
import com.godrill.app.feature.settings.MeScreen
import com.godrill.app.feature.settings.SettingsScreen
import com.godrill.app.feature.stats.StatsScreen

@Composable
fun GoDrillApp() {
    var currentTab by remember { mutableStateOf(TopLevelTab.HOME) }
    val backStacks: Map<TopLevelTab, SnapshotStateList<AppRoute>> = remember {
        mapOf(
            TopLevelTab.HOME to mutableStateListOf<AppRoute>(AppRoute.Home),
            TopLevelTab.BANK to mutableStateListOf<AppRoute>(AppRoute.Bank),
            TopLevelTab.NOTEBOOK to mutableStateListOf<AppRoute>(AppRoute.Notebook),
            TopLevelTab.ME to mutableStateListOf<AppRoute>(AppRoute.Me),
        )
    }

    val currentStack = backStacks.getValue(currentTab)
    val topRoute = currentStack.lastOrNull() ?: AppRoute.Home
    val showBottomBar = topRoute is AppRoute.Home ||
        topRoute is AppRoute.Bank ||
        topRoute is AppRoute.Notebook ||
        topRoute is AppRoute.Me

    fun navigate(route: AppRoute) {
        currentStack.add(route)
    }

    fun popBack() {
        if (currentStack.size > 1) {
            currentStack.removeAt(currentStack.lastIndex)
        }
    }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    TopLevelTab.entries.forEach { tab ->
                        val icon = when (tab) {
                            TopLevelTab.HOME -> Icons.Default.Home
                            TopLevelTab.BANK -> Icons.Default.MenuBook
                            TopLevelTab.NOTEBOOK -> Icons.Default.Book
                            TopLevelTab.ME -> Icons.Default.Person
                        }
                        NavigationBarItem(
                            selected = currentTab == tab,
                            onClick = { currentTab = tab },
                            icon = { Icon(icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = if (showBottomBar) innerPadding.calculateBottomPadding() else innerPadding.calculateBottomPadding()),
        ) {
            NavDisplay(
                backStack = currentStack,
                onBack = { popBack() },
                entryProvider = { route ->
                    NavEntry(route) {
                        when (route) {
                            AppRoute.Home -> HomeScreen(
                                onOpenPractice = { navigate(AppRoute.Practice(it)) },
                                onOpenRandomFilter = { navigate(AppRoute.RandomFilter) },
                                onGoBank = { currentTab = TopLevelTab.BANK },
                                onOpenExamHome = { navigate(AppRoute.ExamHome) },
                                onOpenExamTaking = { navigate(AppRoute.ExamTaking(it)) },
                            )

                            AppRoute.Bank -> BankScreen(
                                onOpenCategory = { id, name -> navigate(AppRoute.CategoryQuestions(id, name)) },
                                onOpenRandomFilter = { navigate(AppRoute.RandomFilter) },
                                onOpenSearch = { navigate(AppRoute.Search) },
                                onCreateQuestion = { navigate(AppRoute.QuestionEditor(null)) },
                                onOpenPractice = { navigate(AppRoute.Practice(it)) },
                                onOpenCategoryManager = { navigate(AppRoute.CategoryManager) },
                            )

                            AppRoute.Notebook -> NotebookScreen(
                                onOpenQuestionDetail = { navigate(AppRoute.QuestionDetail(it)) },
                                onOpenPractice = { navigate(AppRoute.Practice(it)) },
                            )

                            AppRoute.Me -> MeScreen(
                                onOpenStats = { navigate(AppRoute.Stats) },
                                onOpenAiConfig = { navigate(AppRoute.AiConfig) },
                                onOpenAiGenerate = { navigate(AppRoute.AiGenerate) },
                                onOpenExamHome = { navigate(AppRoute.ExamHome) },
                                onOpenBackupRestore = { navigate(AppRoute.BackupRestore) },
                                onOpenBankImportExport = { navigate(AppRoute.BankImportExport) },
                                onOpenHiddenQuestions = { navigate(AppRoute.HiddenQuestions) },
                                onOpenSettings = { navigate(AppRoute.Settings) },
                                onOpenAbout = { navigate(AppRoute.About) },
                            )

                            is AppRoute.CategoryQuestions -> CategoryQuestionsScreen(
                                categoryId = route.categoryId,
                                categoryName = route.categoryName,
                                onBack = { popBack() },
                                onOpenQuestionDetail = { navigate(AppRoute.QuestionDetail(it)) },
                                onOpenPractice = { navigate(AppRoute.Practice(it)) },
                            )

                            AppRoute.CategoryManager -> CategoryManagerScreen(
                                onBack = { popBack() },
                            )

                            AppRoute.RandomFilter -> RandomFilterScreen(
                                onBack = { popBack() },
                                onOpenPractice = { navigate(AppRoute.Practice(it)) },
                            )

                            AppRoute.Search -> SearchScreen(
                                onBack = { popBack() },
                                onOpenQuestionDetail = { navigate(AppRoute.QuestionDetail(it)) },
                            )

                            is AppRoute.Practice -> PracticeScreen(
                                sessionId = route.sessionId,
                                onBack = { popBack() },
                                onOpenNoteEditor = { navigate(AppRoute.NoteEditor(it)) },
                                onOpenSummary = { sid ->
                                    popBack()
                                    navigate(AppRoute.Summary(sid))
                                },
                                onOpenAiGrading = { navigate(AppRoute.AiGrading(it)) },
                            )

                            is AppRoute.Summary -> SummaryScreen(
                                sessionId = route.sessionId,
                                onDone = { popBack() },
                                onOpenQuestionDetail = { navigate(AppRoute.QuestionDetail(it)) },
                            )

                            is AppRoute.QuestionDetail -> QuestionDetailScreen(
                                questionId = route.questionId,
                                onBack = { popBack() },
                                onEdit = { navigate(AppRoute.QuestionEditor(it)) },
                                onEditNote = { navigate(AppRoute.NoteEditor(it)) },
                                onOpenPractice = { navigate(AppRoute.Practice(it)) },
                                onOpenAiGrading = { navigate(AppRoute.AiGrading(it)) },
                                onOpenAiChat = { navigate(AppRoute.AiChat(it)) },
                            )

                            is AppRoute.QuestionEditor -> QuestionEditorScreen(
                                questionId = route.questionId,
                                onBack = { popBack() },
                            )

                            is AppRoute.NoteEditor -> NoteEditorScreen(
                                questionId = route.questionId,
                                onBack = { popBack() },
                            )

                            is AppRoute.AiGrading -> AiGradingScreen(
                                gradingId = route.gradingId,
                                onBack = { popBack() },
                            )

                            is AppRoute.AiChat -> AiChatScreen(
                                questionId = route.questionId,
                                onBack = { popBack() },
                            )

                            AppRoute.AiGenerate -> AiGenerateScreen(
                                onBack = { popBack() },
                                onEditDraft = { navigate(AppRoute.QuestionEditor(it)) },
                            )

                            AppRoute.ExamHome -> ExamHomeScreen(
                                onBack = { popBack() },
                                onStartNewExam = { navigate(AppRoute.ExamSetup) },
                                onOpenResult = { navigate(AppRoute.ExamResult(it)) },
                            )

                            AppRoute.ExamSetup -> ExamSetupScreen(
                                onBack = { popBack() },
                                onOpenTaking = { navigate(AppRoute.ExamTaking(it)) },
                            )

                            is AppRoute.ExamTaking -> ExamTakingScreen(
                                examId = route.examId,
                                onBack = { popBack() },
                                onFinished = { examId ->
                                    popBack()
                                    navigate(AppRoute.ExamResult(examId))
                                },
                            )

                            is AppRoute.ExamResult -> ExamResultScreen(
                                examId = route.examId,
                                onBack = { popBack() },
                                onOpenQuestionDetail = { navigate(AppRoute.QuestionDetail(it)) },
                            )

                            AppRoute.Stats -> StatsScreen(onBack = { popBack() })
                            AppRoute.AiConfig -> AiConfigScreen(onBack = { popBack() })
                            AppRoute.BackupRestore -> BackupRestoreScreen(onBack = { popBack() })
                            AppRoute.BankImportExport -> BankImportExportScreen(onBack = { popBack() })
                            AppRoute.HiddenQuestions -> HiddenQuestionsScreen(onBack = { popBack() })
                            AppRoute.Settings -> SettingsScreen(onBack = { popBack() })
                            AppRoute.About -> AboutScreen(onBack = { popBack() })
                        }
                    }
                },
            )
        }
    }
}
