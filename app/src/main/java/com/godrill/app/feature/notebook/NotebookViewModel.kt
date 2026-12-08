package com.godrill.app.feature.notebook

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.godrill.app.core.database.entity.NoteEntity
import com.godrill.app.core.database.entity.WrongBookEntity
import com.godrill.app.data.repository.QuestionRepository
import com.godrill.app.domain.model.PracticeMode
import com.godrill.app.domain.model.Question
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

data class WrongQuestionRow(val item: WrongBookEntity, val question: Question)
data class NoteQuestionRow(val note: NoteEntity, val question: Question)

data class NotebookUiState(
    val wrongItems: List<WrongQuestionRow> = emptyList(),
    val favoriteQuestions: List<Question> = emptyList(),
    val noteItems: List<NoteQuestionRow> = emptyList(),
)

sealed interface NotebookEvent {
    data class OpenPractice(val sessionId: String) : NotebookEvent
    data class ShowMessage(val message: String) : NotebookEvent
}

@HiltViewModel
class NotebookViewModel @Inject constructor(
    private val questionRepository: QuestionRepository,
    private val buildPracticeSessionUseCase: BuildPracticeSessionUseCase,
) : ViewModel() {

    private val _events = MutableSharedFlow<NotebookEvent>()
    val events: SharedFlow<NotebookEvent> = _events.asSharedFlow()

    val uiState: StateFlow<NotebookUiState> = combine(
        questionRepository.observeVisibleQuestions(),
        questionRepository.observeWrongBook(),
        questionRepository.observeFavorites(),
        questionRepository.observeAllNotes(),
    ) { questions, wrongs, favs, notes ->
        val qMap = questions.associateBy { it.id }
        NotebookUiState(
            wrongItems = wrongs.mapNotNull { w -> qMap[w.questionId]?.let { WrongQuestionRow(w, it) } },
            favoriteQuestions = favs.mapNotNull { f -> qMap[f.questionId] },
            noteItems = notes.mapNotNull { n -> qMap[n.questionId]?.let { NoteQuestionRow(n, it) } },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotebookUiState())

    fun removeFromWrongBook(questionId: String) {
        viewModelScope.launch {
            questionRepository.removeFromWrongBook(questionId)
            _events.emit(NotebookEvent.ShowMessage("已移出错题本"))
        }
    }

    fun startPractice(mode: PracticeMode) {
        viewModelScope.launch {
            val session = buildPracticeSessionUseCase(mode)
            if (session != null) _events.emit(NotebookEvent.OpenPractice(session.id))
            else _events.emit(NotebookEvent.ShowMessage("暂无可练习的题目"))
        }
    }
}
