package com.godrill.app.feature.exam

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.godrill.app.core.database.GoDrillDatabase
import com.godrill.app.core.database.entity.ExamEntity
import com.godrill.app.core.time.LogicalDayProvider
import com.godrill.app.data.mapper.toDomain
import com.godrill.app.domain.judge.UserAnswer
import com.godrill.app.domain.model.Question
import com.godrill.app.domain.model.QuestionType
import com.godrill.app.domain.usecase.BuildExamUseCase
import com.godrill.app.domain.usecase.SaveExamAnswerUseCase
import com.godrill.app.domain.usecase.SubmitExamUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import javax.inject.Inject

data class ExamTakingUiState(
    val isLoading: Boolean = true,
    val exam: ExamEntity? = null,
    val questions: List<Question> = emptyList(),
    val currentIndex: Int = 0,
    val selectedKeys: Map<String, Set<String>> = emptyMap(),
    val selectedBoolean: Map<String, Boolean> = emptyMap(),
    val remainingSec: Int = 0,
    val isSubmitting: Boolean = false,
) {
    val currentQuestion: Question? get() = questions.getOrNull(currentIndex)
    val answeredCount: Int get() = questions.count { q -> selectedKeys[q.id]?.isNotEmpty() == true || selectedBoolean[q.id] != null }
}

data class ExamResultUiState(
    val isLoading: Boolean = true,
    val exam: ExamEntity? = null,
    val questions: List<Question> = emptyList(),
    val correctByQuestion: Map<String, Boolean?> = emptyMap(),
)

sealed interface ExamEvent {
    data class OpenTaking(val examId: String) : ExamEvent
    data class OpenResult(val examId: String) : ExamEvent
    data class ShowMessage(val message: String) : ExamEvent
    /** 考试不可用时退回上一页 */
    data object Back : ExamEvent
}

@HiltViewModel
class ExamViewModel @Inject constructor(
    private val db: GoDrillDatabase,
    private val buildExamUseCase: BuildExamUseCase,
    private val submitExamUseCase: SubmitExamUseCase,
    private val saveExamAnswerUseCase: SaveExamAnswerUseCase,
    private val logicalDayProvider: LogicalDayProvider,
    private val json: Json,
) : ViewModel() {

    private val _takingState = MutableStateFlow(ExamTakingUiState())
    val takingState: StateFlow<ExamTakingUiState> = _takingState.asStateFlow()

    private val _resultState = MutableStateFlow(ExamResultUiState())
    val resultState: StateFlow<ExamResultUiState> = _resultState.asStateFlow()

    private val _events = MutableSharedFlow<ExamEvent>()
    val events: SharedFlow<ExamEvent> = _events.asSharedFlow()

    val examHistory = db.examDao().observeHistory()

    private var tickerJob: kotlinx.coroutines.Job? = null

    fun buildExam(
        count: Int,
        categoryIds: List<String>,
        difficulties: List<Int>,
        secondsPerQuestion: Int,
    ) {
        viewModelScope.launch {
            val exam = buildExamUseCase(count, categoryIds, difficulties, secondsPerQuestion)
            if (exam != null) {
                _events.emit(ExamEvent.OpenTaking(exam.id))
            } else {
                _events.emit(ExamEvent.ShowMessage("没有符合条件的客观题，请调整筛选"))
            }
        }
    }

    fun loadExam(examId: String) {
        viewModelScope.launch {
            val exam = db.examDao().getById(examId)
            when {
                exam == null || exam.status == "ABANDONED" -> {
                    _events.emit(ExamEvent.ShowMessage("考试不存在或已放弃"))
                    _events.emit(ExamEvent.Back)
                    return@launch
                }
                exam.status != "IN_PROGRESS" -> {
                    // 已交卷的考试直接进成绩页，避免停留在加载页
                    _events.emit(ExamEvent.OpenResult(examId))
                    return@launch
                }
            }
            val ids = runCatching { json.decodeFromString<List<String>>(exam.questionIds) }.getOrDefault(emptyList())
            val questionMap = db.questionDao().getAll().associateBy { it.id }
            val questions = ids.mapNotNull { id -> questionMap[id]?.toDomain(json, db.tagDao().getTagNamesForQuestion(id)) }
            val answers = db.examDao().getAnswers(examId)

            val selectedKeys = mutableMapOf<String, Set<String>>()
            val selectedBoolean = mutableMapOf<String, Boolean>()
            for (a in answers) {
                val q = questionMap[a.questionId] ?: continue
                runCatching {
                    val el = json.parseToJsonElement(a.userAnswer)
                    if (el is JsonArray && QuestionType.valueOf(q.type).isChoiceType) {
                        selectedKeys[a.questionId] = el.map { it.jsonPrimitive.content }.toSet()
                    } else if (el is JsonPrimitive && el.booleanOrNull != null) {
                        selectedBoolean[a.questionId] = el.booleanOrNull!!
                    }
                }
            }

            // 恢复定位：跳到第一个未作答的题目；全部已答则停在最后一题便于交卷
            val resumeIndex = questions.indexOfFirst { q ->
                (selectedKeys[q.id]?.isNotEmpty() != true) && !selectedBoolean.containsKey(q.id)
            }.let { firstUnanswered ->
                when {
                    questions.isEmpty() -> 0
                    firstUnanswered < 0 -> questions.lastIndex
                    else -> firstUnanswered
                }
            }

            _takingState.value = ExamTakingUiState(
                isLoading = false,
                exam = exam,
                questions = questions,
                currentIndex = resumeIndex,
                selectedKeys = selectedKeys,
                selectedBoolean = selectedBoolean,
                remainingSec = remainingSeconds(exam),
            )
            startTicker(exam)
        }
    }

    fun selectChoice(key: String) {
        val state = _takingState.value
        val q = state.currentQuestion ?: return
        val current = state.selectedKeys[q.id].orEmpty()
        val next = if (q.isMultiSelect) {
            if (key in current) current - key else current + key
        } else setOf(key)
        _takingState.value = state.copy(selectedKeys = state.selectedKeys + (q.id to next))
        persistAnswer(q.id, UserAnswer.Choice(next))
    }

    fun selectBoolean(value: Boolean) {
        val state = _takingState.value
        val q = state.currentQuestion ?: return
        _takingState.value = state.copy(selectedBoolean = state.selectedBoolean + (q.id to value))
        persistAnswer(q.id, UserAnswer.TrueFalse(value))
    }

    private fun persistAnswer(questionId: String, answer: UserAnswer) {
        val examId = _takingState.value.exam?.id ?: return
        viewModelScope.launch {
            saveExamAnswerUseCase(examId, questionId, SubmitExamUseCase.encodeExamUserAnswer(answer, json), 0L)
        }
    }

    fun moveTo(delta: Int) {
        val state = _takingState.value
        val target = (state.currentIndex + delta).coerceIn(0, state.questions.lastIndex.coerceAtLeast(0))
        _takingState.value = state.copy(currentIndex = target)
    }

    fun submitExam() {
        val state = _takingState.value
        val exam = state.exam ?: return
        if (state.isSubmitting) return
        _takingState.value = state.copy(isSubmitting = true)
        tickerJob?.cancel()
        viewModelScope.launch {
            runCatching { submitExamUseCase(exam.id) }
                .onSuccess { res ->
                    _events.emit(ExamEvent.OpenResult(exam.id))
                }
                .onFailure {
                    _takingState.value = _takingState.value.copy(isSubmitting = false)
                    _events.emit(ExamEvent.ShowMessage("交卷失败：${it.message ?: "未知错误"}"))
                }
        }
    }

    fun abandonExam(onDone: () -> Unit) {
        val exam = _takingState.value.exam ?: return
        tickerJob?.cancel()
        viewModelScope.launch {
            db.examDao().updateStatus(exam.id, "ABANDONED", logicalDayProvider.nowMillis())
            _events.emit(ExamEvent.ShowMessage("已放弃本次考试（不计入成绩）"))
            onDone()
        }
    }

    fun loadResult(examId: String) {
        viewModelScope.launch {
            val exam = db.examDao().getById(examId)
            if (exam == null) {
                _resultState.value = ExamResultUiState(isLoading = false)
                return@launch
            }
            val ids = runCatching { json.decodeFromString<List<String>>(exam.questionIds) }.getOrDefault(emptyList())
            val questionMap = db.questionDao().getAll().associateBy { it.id }
            val questions = ids.mapNotNull { id -> questionMap[id]?.toDomain(json, db.tagDao().getTagNamesForQuestion(id)) }
            val attempts = db.attemptDao().getBySession(examId).associateBy { it.questionId }
            val correctByQuestion = ids.associateWith { qid ->
                attempts[qid]?.isCorrect?.let { it == 1 }
            }
            _resultState.value = ExamResultUiState(
                isLoading = false,
                exam = exam,
                questions = questions,
                correctByQuestion = correctByQuestion,
            )
        }
    }

    private fun startTicker(exam: ExamEntity) {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (isActive) {
                val remaining = remainingSeconds(exam)
                _takingState.value = _takingState.value.copy(remainingSec = remaining.coerceAtLeast(0))
                if (remaining <= 0) {
                    submitExam()
                    break
                }
                delay(1000)
            }
        }
    }

    private fun remainingSeconds(exam: ExamEntity): Int {
        val endMillis = exam.startedAt + exam.durationLimitSec * 1000L
        return ((endMillis - System.currentTimeMillis()) / 1000L).toInt()
    }
}
