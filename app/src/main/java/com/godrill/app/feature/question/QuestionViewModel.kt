package com.godrill.app.feature.question

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.godrill.app.core.datastore.AiConfigDataSource
import com.godrill.app.core.network.AiResult
import com.godrill.app.core.network.OpenAiCompatClient
import com.godrill.app.data.repository.PracticeRepository
import com.godrill.app.data.repository.QuestionRepository
import com.godrill.app.domain.model.AiGradingRecord
import com.godrill.app.domain.model.Attempt
import com.godrill.app.domain.model.Category
import com.godrill.app.domain.model.DataSource
import com.godrill.app.domain.model.PracticeMode
import com.godrill.app.domain.model.Question
import com.godrill.app.domain.model.ReviewState
import com.godrill.app.domain.usecase.BuildPracticeSessionUseCase
import com.godrill.app.domain.usecase.DeleteQuestionUseCase
import com.godrill.app.domain.validator.QuestionValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

data class QuestionDetailUiState(
    val question: Question? = null,
    val isFavorite: Boolean = false,
    val note: String = "",
    val reviewState: ReviewState? = null,
    val attempts: List<Attempt> = emptyList(),
    val aiGradings: List<AiGradingRecord> = emptyList(),
    val aiConfigured: Boolean = false,
    val isGeneratingExplanation: Boolean = false,
)

sealed interface QuestionEvent {
    data class OpenPractice(val sessionId: String) : QuestionEvent
    data class ShowMessage(val message: String) : QuestionEvent
    data object Deleted : QuestionEvent
    data object Saved : QuestionEvent
}

@HiltViewModel
class QuestionViewModel @Inject constructor(
    private val questionRepository: QuestionRepository,
    private val practiceRepository: PracticeRepository,
    private val deleteQuestionUseCase: DeleteQuestionUseCase,
    private val buildPracticeSessionUseCase: BuildPracticeSessionUseCase,
    private val questionValidator: QuestionValidator,
    private val openAiCompatClient: OpenAiCompatClient,
    private val aiConfigDataSource: AiConfigDataSource,
) : ViewModel() {

    private val _detailState = MutableStateFlow(QuestionDetailUiState())
    val detailState: StateFlow<QuestionDetailUiState> = _detailState.asStateFlow()

    private val _categories = MutableStateFlow<List<Category>>(emptyList())
    val categories: StateFlow<List<Category>> = _categories.asStateFlow()

    private val _events = MutableSharedFlow<QuestionEvent>()
    val events: SharedFlow<QuestionEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            questionRepository.observeCategories().collect { _categories.value = it }
        }
    }

    fun observeDetail(questionId: String) {
        viewModelScope.launch {
            // combine 最多支持 5 个流，这里嵌套两组
            combine(
                combine(
                    questionRepository.observeQuestion(questionId),
                    questionRepository.observeIsFavorite(questionId),
                    questionRepository.observeNote(questionId),
                ) { q, fav, note -> Triple(q, fav, note) },
                practiceRepository.observeReviewState(questionId),
                combine(
                    practiceRepository.observeQuestionAttempts(questionId),
                    practiceRepository.observeAiGradings(questionId),
                    aiConfigDataSource.configFlow,
                ) { attempts, gradings, aiConfig -> Triple(attempts, gradings, aiConfig) },
            ) { (q, fav, note), review, (attempts, gradings, aiConfig) ->
                QuestionDetailUiState(
                    question = q,
                    isFavorite = fav,
                    note = note?.content.orEmpty(),
                    reviewState = review,
                    attempts = attempts,
                    aiGradings = gradings,
                    aiConfigured = aiConfig.isConfigured,
                )
            }.collect { state ->
                _detailState.value = _detailState.value.copy(
                    question = state.question,
                    isFavorite = state.isFavorite,
                    note = state.note,
                    reviewState = state.reviewState,
                    attempts = state.attempts,
                    aiGradings = state.aiGradings,
                    aiConfigured = state.aiConfigured,
                )
            }
        }
    }

    /** AI 生成解析：为缺少解析的题目补写（写入后内置题标记已修改，升级不覆盖） */
    fun generateExplanation(questionId: String) {
        if (_detailState.value.isGeneratingExplanation) return
        viewModelScope.launch {
            val question = questionRepository.getQuestion(questionId) ?: return@launch
            if (!question.explanation.isNullOrBlank()) {
                _events.emit(QuestionEvent.ShowMessage("该题已有解析"))
                return@launch
            }
            _detailState.value = _detailState.value.copy(isGeneratingExplanation = true)
            when (val res = openAiCompatClient.generateExplanation(question)) {
                is AiResult.Success -> {
                    val md = res.data.ifBlank { null }
                    if (md != null) {
                        questionRepository.saveQuestion(question.copy(explanation = md))
                    } else {
                        _events.emit(QuestionEvent.ShowMessage("AI 返回的解析为空，请重试"))
                    }
                }
                is AiResult.Error -> _events.emit(QuestionEvent.ShowMessage(res.message))
            }
            _detailState.value = _detailState.value.copy(isGeneratingExplanation = false)
        }
    }

    suspend fun loadQuestion(questionId: String): Question? = questionRepository.getQuestion(questionId)

    suspend fun loadNote(questionId: String): String =
        questionRepository.observeNote(questionId).first()?.content.orEmpty()

    fun toggleFavorite(questionId: String) {
        viewModelScope.launch { questionRepository.toggleFavorite(questionId) }
    }

    fun startSinglePractice(questionId: String) {
        viewModelScope.launch {
            val session = buildPracticeSessionUseCase(PracticeMode.SINGLE, singleQuestionId = questionId)
            if (session != null) _events.emit(QuestionEvent.OpenPractice(session.id))
        }
    }

    fun deleteQuestion(questionId: String) {
        viewModelScope.launch {
            deleteQuestionUseCase(questionId)
            _events.emit(QuestionEvent.Deleted)
        }
    }

    fun saveQuestion(question: Question) {
        viewModelScope.launch {
            val catIds = questionRepository.getAllCategories().map { it.id }.toSet()
            val errors = questionValidator.validateQuestion(question, catIds)
            if (errors.isNotEmpty()) {
                val msg = errors.first().let { "[${it.rule}] ${it.message}" }
                _events.emit(QuestionEvent.ShowMessage(msg))
                return@launch
            }
            questionRepository.saveQuestion(question)
            _events.emit(QuestionEvent.Saved)
        }
    }

    fun saveNote(questionId: String, content: String) {
        viewModelScope.launch {
            questionRepository.saveNote(questionId, content)
            _events.emit(QuestionEvent.Saved)
        }
    }
}
