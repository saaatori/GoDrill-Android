package com.godrill.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.godrill.app.core.datastore.SettingsDataSource
import com.godrill.app.core.time.LogicalDayProvider
import com.godrill.app.data.repository.PracticeRepository
import com.godrill.app.data.repository.StatsRepository
import com.godrill.app.data.seed.SeedMerger
import com.godrill.app.domain.model.PracticeMode
import com.godrill.app.domain.model.PracticeSession
import com.godrill.app.domain.usecase.BuildPracticeSessionUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val isImportingSeed: Boolean = false,
    val dueCount: Int = 0,
    val dailyReviewedCount: Int = 0,
    val dailyReviewLimit: Int = 100,
    val activeSession: PracticeSession? = null,
    val currentStreak: Int = 0,
    val heatmap: Map<Long, Int> = emptyMap(),
    val todayLogicalDay: Long = 0L,
    val totalQuestions: Int = 0,
)

sealed interface HomeEvent {
    data class OpenPractice(val sessionId: String) : HomeEvent
    data class ShowMessage(val message: String) : HomeEvent
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val practiceRepository: PracticeRepository,
    private val statsRepository: StatsRepository,
    private val settingsDataSource: SettingsDataSource,
    private val seedMerger: SeedMerger,
    private val logicalDayProvider: LogicalDayProvider,
    private val buildPracticeSessionUseCase: BuildPracticeSessionUseCase,
) : ViewModel() {

    private val _events = MutableSharedFlow<HomeEvent>()
    val events: SharedFlow<HomeEvent> = _events.asSharedFlow()

    val uiState: StateFlow<HomeUiState> = combine(
        seedMerger.isImporting,
        practiceRepository.observeDueCount(),
        practiceRepository.observeDailyReviewedCount(),
        practiceRepository.observeActiveSession(),
        combine(statsRepository.observeOverallStats(), settingsDataSource.settingsFlow) { s, cfg -> s to cfg },
    ) { importing, dueCount, reviewedToday, activeSession, (stats, settings) ->
        HomeUiState(
            isImportingSeed = importing,
            dueCount = dueCount,
            dailyReviewedCount = reviewedToday,
            dailyReviewLimit = settings.dailyReviewLimit,
            activeSession = activeSession,
            currentStreak = stats.streak.currentStreak,
            heatmap = stats.heatmap,
            todayLogicalDay = logicalDayProvider.today(),
            totalQuestions = stats.totalQuestions,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun startQuickPractice(mode: PracticeMode) {
        viewModelScope.launch {
            val session = buildPracticeSessionUseCase(mode)
            if (session != null) {
                _events.emit(HomeEvent.OpenPractice(session.id))
            } else {
                val msg = when (mode) {
                    PracticeMode.DAILY_REVIEW -> "今天没有待复习的题目，去题库刷几道新题吧"
                    PracticeMode.WRONG_BOOK -> "错题本目前为空"
                    PracticeMode.FAVORITE -> "还没有收藏任何题目"
                    else -> "暂无可用题目"
                }
                _events.emit(HomeEvent.ShowMessage(msg))
            }
        }
    }
}
