package com.godrill.app.feature.bank

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.godrill.app.core.database.GoDrillDatabase
import com.godrill.app.data.repository.QuestionRepository
import com.godrill.app.domain.model.Category
import com.godrill.app.domain.model.PracticeMode
import com.godrill.app.domain.model.Question
import com.godrill.app.domain.model.QuestionType
import com.godrill.app.domain.usecase.BuildPracticeSessionUseCase
import com.godrill.app.domain.usecase.PracticeFilter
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

data class CategoryNode(
    val category: Category,
    val total: Int,
    val mastered: Int,
    val learning: Int,
    val children: List<CategoryNode> = emptyList(),
)

data class BankUiState(
    val tree: List<CategoryNode> = emptyList(),
    val allCategories: List<Category> = emptyList(),
    val questions: List<Question> = emptyList(),
    val attemptedIds: Set<String> = emptySet(),
    val wrongIds: Set<String> = emptySet(),
    val favoriteIds: Set<String> = emptySet(),
)

sealed interface BankEvent {
    data class OpenPractice(val sessionId: String) : BankEvent
    data class ShowMessage(val message: String) : BankEvent
}

@HiltViewModel
class BankViewModel @Inject constructor(
    private val questionRepository: QuestionRepository,
    private val db: GoDrillDatabase,
    private val buildPracticeSessionUseCase: BuildPracticeSessionUseCase,
) : ViewModel() {

    private val _events = MutableSharedFlow<BankEvent>()
    val events: SharedFlow<BankEvent> = _events.asSharedFlow()

    val uiState: StateFlow<BankUiState> = combine(
        questionRepository.observeCategories(),
        questionRepository.observeVisibleQuestions(),
        db.reviewStateDao().observeAll(),
        db.attemptDao().observeAttemptedQuestionIds(),
        combine(questionRepository.observeWrongBook(), questionRepository.observeFavorites()) { w, f ->
            w.map { it.questionId }.toSet() to f.map { it.questionId }.toSet()
        },
    ) { categories, questions, reviewStates, attempted, (wrongIds, favIds) ->
        val reviewMap = reviewStates.associateBy { it.questionId }
        val qByCat = questions.groupBy { it.categoryId }
        val childrenByParent = categories.filter { it.parentId != null }.groupBy { it.parentId!! }

        val tree = categories.filter { it.parentId == null }.map { parent ->
            val childNodes = childrenByParent[parent.id].orEmpty().map { child ->
                val qs = qByCat[child.id].orEmpty()
                val mastered = qs.count { (reviewMap[it.id]?.intervalDays ?: 0) >= 21 }
                val learning = qs.count { reviewMap[it.id] != null && (reviewMap[it.id]?.intervalDays ?: 0) < 21 }
                CategoryNode(child, qs.size, mastered, learning)
            }
            val directQs = qByCat[parent.id].orEmpty()
            val total = directQs.size + childNodes.sumOf { it.total }
            val mastered = directQs.count { (reviewMap[it.id]?.intervalDays ?: 0) >= 21 } + childNodes.sumOf { it.mastered }
            val learning = directQs.count { reviewMap[it.id] != null && (reviewMap[it.id]?.intervalDays ?: 0) < 21 } + childNodes.sumOf { it.learning }
            CategoryNode(parent, total, mastered, learning, childNodes)
        }

        BankUiState(
            tree = tree,
            allCategories = categories,
            questions = questions,
            attemptedIds = attempted.toSet(),
            wrongIds = wrongIds,
            favoriteIds = favIds,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BankUiState())

    fun startCategoryPractice(categoryId: String, onlyUnattempted: Boolean) {
        viewModelScope.launch {
            val session = buildPracticeSessionUseCase(
                mode = PracticeMode.SEQUENTIAL,
                filter = PracticeFilter(categoryIds = listOf(categoryId), onlyUnattempted = onlyUnattempted),
            )
            if (session != null) _events.emit(BankEvent.OpenPractice(session.id))
            else _events.emit(BankEvent.ShowMessage("没有符合条件的题目"))
        }
    }

    fun startRandomPractice(
        categoryIds: List<String>,
        difficulties: List<Int>,
        types: List<QuestionType>,
        onlyUnattempted: Boolean,
        onlyWrongBefore: Boolean,
    ) {
        viewModelScope.launch {
            val session = buildPracticeSessionUseCase(
                mode = PracticeMode.RANDOM,
                filter = PracticeFilter(
                    categoryIds = categoryIds,
                    difficulties = difficulties,
                    types = types,
                    onlyUnattempted = onlyUnattempted,
                    onlyWrongBefore = onlyWrongBefore,
                ),
            )
            if (session != null) _events.emit(BankEvent.OpenPractice(session.id))
            else _events.emit(BankEvent.ShowMessage("没有符合筛选条件的题目"))
        }
    }

    fun startSingleQuestion(questionId: String) {
        viewModelScope.launch {
            val session = buildPracticeSessionUseCase(PracticeMode.SINGLE, singleQuestionId = questionId)
            if (session != null) _events.emit(BankEvent.OpenPractice(session.id))
        }
    }

    fun createCategory(parentId: String?, name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val siblings = questionRepository.getAllCategories().filter { it.parentId == parentId }
            val nextOrder = (siblings.maxOfOrNull { it.sortOrder } ?: 0) + 1
            questionRepository.createCategory(parentId, name, nextOrder)
            _events.emit(BankEvent.ShowMessage("分类已创建"))
        }
    }

    fun renameCategory(categoryId: String, name: String, sortOrder: Int) {
        if (name.isBlank()) return
        viewModelScope.launch {
            questionRepository.updateCategory(categoryId, name, sortOrder)
            _events.emit(BankEvent.ShowMessage("分类已更新"))
        }
    }

    /** 在同级内上移/下移分类：先规范化同级 sortOrder，再交换目标与相邻项 */
    fun moveCategory(categoryId: String, up: Boolean) {
        viewModelScope.launch {
            val all = questionRepository.getAllCategories()
            val target = all.firstOrNull { it.id == categoryId } ?: return@launch
            val siblings = all
                .filter { it.parentId == target.parentId }
                .sortedWith(compareBy({ it.sortOrder }, { it.name }))
            val index = siblings.indexOfFirst { it.id == categoryId }
            if (index < 0) return@launch
            val swapWith = if (up) index - 1 else index + 1
            if (swapWith < 0 || swapWith >= siblings.size) return@launch
            val order = siblings.map { it.id }.toMutableList()
            java.util.Collections.swap(order, index, swapWith)
            order.forEachIndexed { i, id ->
                val cat = siblings.first { it.id == id }
                questionRepository.updateCategory(id, cat.name, i + 1)
            }
        }
    }

    fun restoreDefaultCategory(categoryId: String) {
        viewModelScope.launch {
            val ok = questionRepository.restoreDefaultCategory(categoryId)
            _events.emit(BankEvent.ShowMessage(if (ok) "已恢复默认名称与排序" else "未找到内置默认分类"))
        }
    }

    fun deleteCategory(categoryId: String) {
        viewModelScope.launch {
            questionRepository.deleteCategory(categoryId)
                .onSuccess { _events.emit(BankEvent.ShowMessage("分类已删除")) }
                .onFailure { _events.emit(BankEvent.ShowMessage(it.message ?: "无法删除分类")) }
        }
    }
}
