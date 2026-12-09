package com.godrill.app.feature.practice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.godrill.app.core.database.GoDrillDatabase
import com.godrill.app.core.database.entity.AiGradingEntity
import com.godrill.app.core.datastore.AiConfigDataSource
import com.godrill.app.core.network.AiResult
import com.godrill.app.core.network.OpenAiCompatClient
import com.godrill.app.core.time.LogicalDayProvider
import com.godrill.app.data.repository.PracticeRepository
import com.godrill.app.data.repository.QuestionRepository
import com.godrill.app.domain.judge.JudgeResult
import com.godrill.app.domain.judge.UserAnswer
import com.godrill.app.domain.model.Attempt
import com.godrill.app.domain.model.PracticeSession
import com.godrill.app.domain.model.Question
import com.godrill.app.domain.model.QuestionType
import com.godrill.app.domain.model.SelfRating
import com.godrill.app.domain.usecase.SubmitAnswerUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import javax.inject.Inject

data class QuestionAnswerState(
    val selectedKeys: Set<String> = emptySet(),
    val selectedBoolean: Boolean? = null,
    val subjectiveText: String = "",
    val answerRevealed: Boolean = false,
    val submitted: Boolean = false,
    val isSubmitting: Boolean = false,
    val judgeResult: JudgeResult? = null,
    val selfRating: SelfRating? = null,
    val attemptId: Long? = null,
)

data class PracticeUiState(
    val isLoading: Boolean = true,
    val session: PracticeSession? = null,
    val questions: List<Question> = emptyList(),
    val currentIndex: Int = 0,
    val answerStates: Map<String, QuestionAnswerState> = emptyMap(),
    val isFavorite: Boolean = false,
    val currentNote: String = "",
    val aiConfigured: Boolean = false,
    val isGradingAi: Boolean = false,
    val endedEarlyMessage: String? = null,
) {
    val currentQuestion: Question?
        get() = questions.getOrNull(currentIndex)
}

data class SummaryUiState(
    val session: PracticeSession? = null,
    val attempts: List<Attempt> = emptyList(),
    val wrongQuestions: List<Question> = emptyList(),
    val objectiveTotal: Int = 0,
    val objectiveCorrect: Int = 0,
    val totalDurationMs: Long = 0L,
    val ratingDistribution: Map<SelfRating, Int> = emptyMap(),
)

sealed interface PracticeEvent {
    data class OpenSummary(val sessionId: String) : PracticeEvent
    data class OpenAiGrading(val gradingId: Long) : PracticeEvent
    data class ShowMessage(val message: String) : PracticeEvent
}

@HiltViewModel
class PracticeViewModel @Inject constructor(
    private val practiceRepository: PracticeRepository,
    private val questionRepository: QuestionRepository,
    private val submitAnswerUseCase: SubmitAnswerUseCase,
    private val aiConfigDataSource: AiConfigDataSource,
    private val openAiCompatClient: OpenAiCompatClient,
    private val db: GoDrillDatabase,
    private val logicalDayProvider: LogicalDayProvider,
    private val json: Json,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PracticeUiState())
    val uiState: StateFlow<PracticeUiState> = _uiState.asStateFlow()

    private val _summaryState = MutableStateFlow(SummaryUiState())
    val summaryState: StateFlow<SummaryUiState> = _summaryState.asStateFlow()

    private val _events = MutableSharedFlow<PracticeEvent>()
    val events: SharedFlow<PracticeEvent> = _events.asSharedFlow()

    private var questionStartedAtMillis: Long = System.currentTimeMillis()

    fun loadSession(sessionId: String) {
        viewModelScope.launch {
            val session = practiceRepository.getSession(sessionId)
            val aiConfig = aiConfigDataSource.getConfig()
            if (session == null) {
                _uiState.update { it.copy(isLoading = false, endedEarlyMessage = "练习会话不存在") }
                return@launch
            }
            // 加载时过滤已删除或已隐藏的题目（§9.8）
            val visibleQuestions = questionRepository.getVisibleQuestionsByIds(session.questionIds)
            if (visibleQuestions.isEmpty()) {
                practiceRepository.finishSession(sessionId)
                _uiState.update { it.copy(isLoading = false, endedEarlyMessage = "题目已删除，本次练习提前结束") }
                _events.emit(PracticeEvent.OpenSummary(sessionId))
                return@launch
            }
            val safeIndex = session.currentIndex.coerceIn(0, visibleQuestions.lastIndex)
            // 整体重建 answerStates：既清除上一组练习的残留状态，
            // 也根据本会话已有的作答记录恢复“已提交”状态，防止进程重启后重复提交
            val answerStates = restoreAnswerStates(sessionId, visibleQuestions)
            questionStartedAtMillis = System.currentTimeMillis()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    session = session,
                    questions = visibleQuestions,
                    currentIndex = safeIndex,
                    answerStates = answerStates,
                    isGradingAi = false,
                    aiConfigured = aiConfig.isConfigured,
                )
            }
            refreshMetaForCurrent()
        }
    }

    private suspend fun restoreAnswerStates(
        sessionId: String,
        questions: List<Question>,
    ): Map<String, QuestionAnswerState> {
        val attempts = practiceRepository.getSessionAttempts(sessionId)
        if (attempts.isEmpty()) return emptyMap()
        val latestByQuestion = attempts
            .groupBy { it.questionId }
            .mapValues { (_, list) -> list.maxByOrNull { it.answeredAt } }

        return questions.mapNotNull { q ->
            val attempt = latestByQuestion[q.id] ?: return@mapNotNull null
            var selectedKeys = emptySet<String>()
            var selectedBoolean: Boolean? = null
            attempt.userAnswer?.let { raw ->
                runCatching {
                    val element = json.parseToJsonElement(raw)
                    when {
                        element is JsonArray && q.type.isChoiceType ->
                            selectedKeys = element.map { it.jsonPrimitive.content }.toSet()
                        element is JsonPrimitive && element.booleanOrNull != null &&
                            q.type == QuestionType.TRUE_FALSE ->
                            selectedBoolean = element.booleanOrNull
                    }
                }
            }
            q.id to QuestionAnswerState(
                selectedKeys = selectedKeys,
                selectedBoolean = selectedBoolean,
                subjectiveText = if (q.type.isObjective) "" else attempt.userAnswer.orEmpty().take(4000),
                answerRevealed = true,
                submitted = true,
                judgeResult = if (q.type.isObjective) {
                    JudgeResult(
                        isCorrect = attempt.isCorrect == true,
                        choiceResult = attempt.choiceResult,
                        quality = attempt.selfRating,
                    )
                } else {
                    null
                },
                selfRating = if (q.type.isObjective) null else SelfRating.fromQuality(attempt.selfRating),
                attemptId = attempt.id,
            )
        }.toMap()
    }

    fun loadSummary(sessionId: String) {
        viewModelScope.launch {
            val session = practiceRepository.getSession(sessionId)
            val attempts = practiceRepository.getSessionAttempts(sessionId)
            val objAttempts = attempts.filter { it.isCorrect != null }
            val wrongIds = objAttempts.filter { it.isCorrect == false }.map { it.questionId }.distinct()
            val wrongQs = questionRepository.getVisibleQuestionsByIds(wrongIds)
            val dist = attempts.groupBy { SelfRating.fromQuality(it.selfRating) }.mapValues { it.value.size }
            _summaryState.value = SummaryUiState(
                session = session,
                attempts = attempts,
                wrongQuestions = wrongQs,
                objectiveTotal = objAttempts.size,
                objectiveCorrect = objAttempts.count { it.isCorrect == true },
                totalDurationMs = attempts.sumOf { it.durationMs },
                ratingDistribution = dist,
            )
        }
    }

    fun selectChoice(key: String) {
        val q = _uiState.value.currentQuestion ?: return
        val current = _uiState.value.answerStates[q.id] ?: QuestionAnswerState()
        if (current.submitted) return
        val nextKeys = if (q.isMultiSelect) {
            if (key in current.selectedKeys) current.selectedKeys - key else current.selectedKeys + key
        } else {
            setOf(key)
        }
        updateAnswerState(q.id, current.copy(selectedKeys = nextKeys))
    }

    fun selectBoolean(value: Boolean) {
        val q = _uiState.value.currentQuestion ?: return
        val current = _uiState.value.answerStates[q.id] ?: QuestionAnswerState()
        if (current.submitted) return
        updateAnswerState(q.id, current.copy(selectedBoolean = value))
    }

    fun updateSubjectiveText(text: String) {
        val q = _uiState.value.currentQuestion ?: return
        val current = _uiState.value.answerStates[q.id] ?: QuestionAnswerState()
        val trimmed = if (text.length > 4000) text.take(4000) else text
        updateAnswerState(q.id, current.copy(subjectiveText = trimmed))
    }

    fun revealSubjectiveAnswer() {
        val q = _uiState.value.currentQuestion ?: return
        val current = _uiState.value.answerStates[q.id] ?: QuestionAnswerState()
        updateAnswerState(q.id, current.copy(answerRevealed = true))
    }

    fun submitObjective() {
        val state = _uiState.value
        val q = state.currentQuestion ?: return
        val current = state.answerStates[q.id] ?: QuestionAnswerState()
        if (current.submitted || current.isSubmitting) return

        val userAnswer = when {
            q.type.isChoiceType -> {
                if (current.selectedKeys.isEmpty()) return
                UserAnswer.Choice(current.selectedKeys)
            }
            else -> {
                val b = current.selectedBoolean ?: return
                UserAnswer.TrueFalse(b)
            }
        }

        // 同步标记 submitting，防止快速连点导致重复记账
        updateAnswerState(q.id, current.copy(isSubmitting = true))

        viewModelScope.launch {
            val duration = (System.currentTimeMillis() - questionStartedAtMillis).coerceAtLeast(0L)
            val res = submitAnswerUseCase(
                question = q,
                userAnswer = userAnswer,
                sessionId = state.session?.id,
                durationMs = duration,
            )
            updateAnswerState(
                q.id,
                current.copy(
                    isSubmitting = false,
                    submitted = true,
                    answerRevealed = true,
                    judgeResult = res.judgeResult,
                    attemptId = res.attemptId,
                ),
            )
            if (res.removedFromWrongBook) {
                _events.emit(PracticeEvent.ShowMessage("连续答对 3 次，已自动移出错题本"))
            }
        }
    }

    fun submitSubjectiveSelfRating(rating: SelfRating) {
        val state = _uiState.value
        val q = state.currentQuestion ?: return
        val current = state.answerStates[q.id] ?: QuestionAnswerState()
        if (current.submitted || current.isSubmitting) return

        // 同步标记 submitting，防止连点导致重复自评
        updateAnswerState(q.id, current.copy(isSubmitting = true))

        viewModelScope.launch {
            val duration = (System.currentTimeMillis() - questionStartedAtMillis).coerceAtLeast(0L)
            val res = submitAnswerUseCase(
                question = q,
                userAnswer = UserAnswer.Text(current.subjectiveText),
                selfRating = rating,
                sessionId = state.session?.id,
                durationMs = duration,
            )
            updateAnswerState(
                q.id,
                current.copy(
                    isSubmitting = false,
                    submitted = true,
                    answerRevealed = true,
                    selfRating = rating,
                    attemptId = res.attemptId,
                ),
            )
        }
    }

    fun requestAiGrading() {
        val state = _uiState.value
        val q = state.currentQuestion ?: return
        val current = state.answerStates[q.id] ?: QuestionAnswerState()
        if (current.subjectiveText.isBlank()) {
            viewModelScope.launch { _events.emit(PracticeEvent.ShowMessage("请先输入您的作答内容")) }
            return
        }
        if (_uiState.value.isGradingAi) return
        // 同步标记评分中，防止连点重复请求
        _uiState.update { it.copy(isGradingAi = true) }
        viewModelScope.launch {
            when (val result = openAiCompatClient.gradeAnswer(q, current.subjectiveText)) {
                is AiResult.Success -> {
                    val config = aiConfigDataSource.getConfig()
                    val gradingId = db.aiGradingDao().insert(
                        AiGradingEntity(
                            questionId = q.id,
                            attemptId = current.attemptId,
                            userAnswer = current.subjectiveText,
                            score = result.data.score,
                            result = json.encodeToString(result.data),
                            model = config.model,
                            createdAt = logicalDayProvider.nowMillis(),
                        ),
                    )
                    _uiState.update { it.copy(isGradingAi = false) }
                    _events.emit(PracticeEvent.OpenAiGrading(gradingId))
                }
                is AiResult.Error -> {
                    _uiState.update { it.copy(isGradingAi = false) }
                    _events.emit(PracticeEvent.ShowMessage(result.message))
                }
            }
        }
    }

    fun moveTo(delta: Int) {
        val state = _uiState.value
        val session = state.session ?: return
        val target = state.currentIndex + delta
        if (target < 0) return
        if (target >= state.questions.size) {
            viewModelScope.launch {
                practiceRepository.finishSession(session.id)
                _events.emit(PracticeEvent.OpenSummary(session.id))
            }
            return
        }
        questionStartedAtMillis = System.currentTimeMillis()
        _uiState.update { it.copy(currentIndex = target) }
        viewModelScope.launch {
            practiceRepository.updateSessionIndex(session.id, target)
            refreshMetaForCurrent()
        }
    }

    fun toggleFavorite() {
        val q = _uiState.value.currentQuestion ?: return
        viewModelScope.launch {
            val fav = questionRepository.toggleFavorite(q.id)
            _uiState.update { it.copy(isFavorite = fav) }
        }
    }

    private suspend fun refreshMetaForCurrent() {
        val q = _uiState.value.currentQuestion ?: return
        val fav = questionRepository.observeIsFavorite(q.id).first()
        val note = questionRepository.observeNote(q.id).first()?.content.orEmpty()
        _uiState.update { it.copy(isFavorite = fav, currentNote = note) }
    }

    private fun updateAnswerState(questionId: String, newState: QuestionAnswerState) {
        _uiState.update { it.copy(answerStates = it.answerStates + (questionId to newState)) }
    }
}
