package com.godrill.app.feature.aigenerate

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.godrill.app.core.network.AiQuestionSpec
import com.godrill.app.core.network.AiResult
import com.godrill.app.core.network.OpenAiCompatClient
import com.godrill.app.data.repository.QuestionRepository
import com.godrill.app.domain.model.AnswerMode
import com.godrill.app.domain.model.Category
import com.godrill.app.domain.model.DataSource
import com.godrill.app.domain.model.Question
import com.godrill.app.domain.model.QuestionOption
import com.godrill.app.domain.model.QuestionType
import com.godrill.app.domain.usecase.DeleteQuestionUseCase
import com.godrill.app.domain.validator.QuestionValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class AiGenerateViewModel @Inject constructor(
    private val questionRepository: QuestionRepository,
    private val openAiCompatClient: OpenAiCompatClient,
    private val questionValidator: QuestionValidator,
    private val deleteQuestionUseCase: DeleteQuestionUseCase,
    private val json: Json,
) : ViewModel() {

    val categories: StateFlow<List<Category>> = questionRepository.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pendingReview = questionRepository.observePendingReview()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating = _isGenerating.asStateFlow()

    private val _messages = MutableSharedFlow<String>()
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    fun generate(
        categoryId: String,
        type: QuestionType,
        difficulty: Int,
        count: Int,
        topicHint: String,
    ) {
        if (_isGenerating.value) return
        val category = categories.value.firstOrNull { it.id == categoryId } ?: return
        _isGenerating.value = true
        viewModelScope.launch {
            val spec = AiQuestionSpec(
                categoryName = category.name,
                type = type,
                difficulty = difficulty,
                count = count,
                topicHint = topicHint,
            )
            when (val res = openAiCompatClient.generateQuestions(spec)) {
                is AiResult.Error -> _messages.emit(res.message)
                is AiResult.Success -> {
                    val catIds = questionRepository.getAllCategories().map { it.id }.toSet()
                    var saved = 0
                    val failures = mutableListOf<String>()
                    for (draft in res.data) {
                        val question = draft.toQuestion(categoryId, type, difficulty)
                        val errors = questionValidator.validateQuestion(question, catIds)
                        if (errors.isEmpty()) {
                            questionRepository.saveAIDraft(question)
                            saved++
                        } else {
                            failures += errors.first().let { "[${it.rule}] ${it.message}" }
                        }
                    }
                    val failNote = if (failures.isEmpty()) "" else "（${failures.size} 题校验未通过被丢弃）"
                    _messages.emit("已生成 $saved 道待审核题目$failNote")
                }
            }
            _isGenerating.value = false
        }
    }

    fun approve(questionId: String) {
        viewModelScope.launch {
            questionRepository.approveReviewQuestion(questionId)
            _messages.emit("已采纳入正式题库")
        }
    }

    fun delete(questionId: String) {
        viewModelScope.launch {
            deleteQuestionUseCase(questionId)
            _messages.emit("已删除草稿")
        }
    }

    private fun com.godrill.app.core.network.AiQuestionDraft.toQuestion(
        categoryId: String,
        type: QuestionType,
        difficulty: Int,
    ): Question {
        var choiceAnswer: List<String>? = null
        var booleanAnswer: Boolean? = null
        when (val ans = answer) {
            is JsonArray -> choiceAnswer = ans.mapNotNull { el ->
                runCatching { el.jsonPrimitive.content }.getOrNull()
            }
            is JsonPrimitive -> booleanAnswer = ans.booleanOrNull
            else -> Unit
        }
        return Question(
            id = "ai-${UUID.randomUUID()}",
            type = type,
            categoryId = categoryId,
            difficulty = difficulty,
            stem = stem.trim(),
            options = options?.map { QuestionOption(it.key.trim().uppercase(), it.text.trim()) }
                ?.filter { it.key.isNotBlank() && it.text.isNotBlank() },
            answerMode = answerMode?.let { runCatching { AnswerMode.valueOf(it) }.getOrNull() },
            choiceAnswer = choiceAnswer?.map { it.trim().uppercase() },
            booleanAnswer = booleanAnswer,
            referenceAnswer = referenceAnswer?.trim(),
            keyPoints = keyPoints?.map { it.trim() }?.filter { it.isNotEmpty() },
            explanation = explanation?.trim()?.ifBlank { null },
            tags = tags.map { it.trim() }.filter { it.isNotEmpty() },
            sortOrder = 999,
            source = DataSource.AI,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiGenerateScreen(
    onBack: () -> Unit,
    onEditDraft: (String) -> Unit,
    viewModel: AiGenerateViewModel = hiltViewModel(),
) {
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val pending by viewModel.pendingReview.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var selectedType by remember { mutableStateOf(QuestionType.SINGLE_CHOICE) }
    var selectedDifficulty by remember { mutableIntStateOf(2) }
    var count by remember { mutableIntStateOf(5) }
    var topicHint by remember { mutableStateOf("") }

    LaunchedEffect(categories) {
        if (selectedCategory == null) {
            selectedCategory = categories.firstOrNull { it.parentId != null }?.id
        }
    }
    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AI 出题与审核") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("生成设置", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "生成的题目进入「待审核」状态，不会出现在练习与搜索中；人工确认采纳后才进入题库。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text("二级分类", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                categories.filter { it.parentId != null }.forEach { c ->
                    FilterChip(
                        selected = selectedCategory == c.id,
                        onClick = { selectedCategory = c.id },
                        label = { Text(c.name) },
                    )
                }
            }

            Text("题型", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                QuestionType.entries.forEach { t ->
                    FilterChip(
                        selected = selectedType == t,
                        onClick = { selectedType = t },
                        label = { Text(questionTypeLabelOf(t)) },
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("难度", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1 to "简单", 2 to "中等", 3 to "困难").forEach { (d, label) ->
                            FilterChip(
                                selected = selectedDifficulty == d,
                                onClick = { selectedDifficulty = d },
                                label = { Text(label) },
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("数量", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(3, 5, 10).forEach { c ->
                            FilterChip(
                                selected = count == c,
                                onClick = { count = c },
                                label = { Text("$c 题") },
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = topicHint,
                onValueChange = { topicHint = it },
                label = { Text("主题侧重（可选，如：channel 底层实现）") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            Button(
                onClick = {
                    val catId = selectedCategory
                    if (catId != null) {
                        viewModel.generate(catId, selectedType, selectedDifficulty, count, topicHint)
                    }
                },
                enabled = !isGenerating && selectedCategory != null,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(modifier = Modifier.padding(end = 8.dp))
                    Text("生成中…")
                } else {
                    Text("开始生成")
                }
            }

            if (pending.isNotEmpty()) {
                Text(
                    "待审核（${pending.size}）",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                pending.forEach { q ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(
                                q.stem.replace("\n", " "),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${questionTypeLabelOf(q.type)} · ${difficultyLabelOf(q.difficulty)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { onEditDraft(q.id) }) { Text("编辑") }
                                TextButton(onClick = { viewModel.approve(q.id) }) { Text("采纳") }
                                TextButton(onClick = { viewModel.delete(q.id) }) { Text("删除") }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun questionTypeLabelOf(type: QuestionType): String = when (type) {
    QuestionType.SINGLE_CHOICE -> "单选"
    QuestionType.MULTI_CHOICE -> "多选"
    QuestionType.TRUE_FALSE -> "判断"
    QuestionType.CODE_READING -> "代码阅读"
    QuestionType.SHORT_ANSWER -> "问答"
    QuestionType.SCENARIO -> "场景设计"
}

private fun difficultyLabelOf(difficulty: Int): String = when (difficulty) {
    1 -> "简单"
    2 -> "中等"
    else -> "困难"
}
