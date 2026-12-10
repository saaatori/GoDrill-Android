package com.godrill.app.feature.question

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.godrill.app.core.designsystem.MarkdownText
import com.godrill.app.domain.model.AnswerMode
import com.godrill.app.domain.model.DataSource
import com.godrill.app.domain.model.Question
import com.godrill.app.domain.model.QuestionOption
import com.godrill.app.domain.model.QuestionType
import com.godrill.app.feature.bank.difficultyLabel
import com.godrill.app.feature.bank.questionTypeLabel
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestionDetailScreen(
    questionId: String,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onEditNote: (String) -> Unit,
    onOpenPractice: (String) -> Unit,
    onOpenAiGrading: (Long) -> Unit,
    onOpenAiChat: (String) -> Unit = {},
    viewModel: QuestionViewModel = hiltViewModel(),
) {
    val state by viewModel.detailState.collectAsStateWithLifecycle()
    var showDeleteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(questionId) { viewModel.observeDetail(questionId) }
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is QuestionEvent.OpenPractice -> onOpenPractice(event.sessionId)
                is QuestionEvent.Deleted -> onBack()
                else -> Unit
            }
        }
    }

    val q = state.question

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("题目详情") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (q != null) {
                        IconButton(onClick = { viewModel.toggleFavorite(q.id) }) {
                            Icon(if (state.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder, contentDescription = "收藏")
                        }
                        IconButton(onClick = { onEditNote(q.id) }) {
                            Icon(Icons.Default.EditNote, contentDescription = "写笔记")
                        }
                        IconButton(onClick = { onOpenAiChat(q.id) }) {
                            Icon(Icons.Default.Forum, contentDescription = "AI 追问")
                        }
                        IconButton(onClick = { onEdit(q.id) }) {
                            Icon(Icons.Default.Edit, contentDescription = "编辑")
                        }
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "删除")
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        if (q == null) return@Scaffold

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = {}, label = { Text(questionTypeLabel(q.type)) })
                AssistChip(onClick = {}, label = { Text(difficultyLabel(q.difficulty)) })
                AssistChip(onClick = {}, label = { Text(if (q.source == DataSource.BUILTIN) "内置" else "自建") })
            }

            MarkdownText(content = q.stem)

            if (!q.options.isNullOrEmpty()) {
                q.options.forEach { opt ->
                    Text("${opt.key}. ${opt.text}", style = MaterialTheme.typography.bodyLarge)
                }
            }

            HorizontalDivider()
            Text("答案", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            when {
                q.choiceAnswer != null -> Text("正确答案：${q.choiceAnswer.joinToString(", ")}")
                q.booleanAnswer != null -> Text("正确答案：${if (q.booleanAnswer) "正确" else "错误"}")
                !q.referenceAnswer.isNullOrBlank() -> MarkdownText(content = q.referenceAnswer)
            }

            if (!q.keyPoints.isNullOrEmpty()) {
                Text("评分要点", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                q.keyPoints.forEach { Text("• $it") }
            }

            if (q.explanation.isNullOrBlank()) {
                if (state.aiConfigured) {
                    OutlinedButton(
                        onClick = { viewModel.generateExplanation(q.id) },
                        enabled = !state.isGeneratingExplanation,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (state.isGeneratingExplanation) {
                            CircularProgressIndicator(modifier = Modifier.padding(end = 8.dp))
                            Text("AI 正在生成解析…")
                        } else {
                            Text("AI 生成解析")
                        }
                    }
                }
            } else {
                Text("解析", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                MarkdownText(content = q.explanation)
            }

            if (state.note.isNotBlank()) {
                Text("我的笔记", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                MarkdownText(content = state.note)
            }

            state.reviewState?.let { rs ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text("复习状态", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text("连续成功：${rs.repetitions} 次 · 间隔：${rs.intervalDays} 天 · EF：${"%.2f".format(rs.easeFactor)} · 遗忘：${rs.lapses} 次")
                    }
                }
            }

            if (state.aiGradings.isNotEmpty()) {
                Text("AI 评分历史", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                state.aiGradings.forEach { g ->
                    Card(modifier = Modifier.fillMaxWidth().clickable { onOpenAiGrading(g.id) }) {
                        ListItem(
                            headlineContent = { Text("得分：${g.score} / 100") },
                            supportingContent = { Text("模型：${g.model}") },
                        )
                    }
                }
            }

            Button(onClick = { viewModel.startSinglePractice(q.id) }, modifier = Modifier.fillMaxWidth()) {
                Text("练习此题")
            }
        }
    }

    if (showDeleteDialog && q != null) {
        val isBuiltin = q.source == DataSource.BUILTIN
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(if (isBuiltin) "隐藏内置题目" else "彻底删除题目") },
            text = {
                Text(
                    if (isBuiltin) "隐藏后该题将不出现在列表与练习中，历史记录会保留，可在「我的 → 已隐藏题目」恢复。"
                    else "确定彻底删除这道自建题目吗？相关的作答记录、复习状态、笔记和 AI 评分也将一并删除且无法恢复。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    viewModel.deleteQuestion(q.id)
                }) { Text(if (isBuiltin) "隐藏" else "删除") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("取消") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuestionEditorScreen(
    questionId: String?,
    onBack: () -> Unit,
    viewModel: QuestionViewModel = hiltViewModel(),
) {
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var type by remember { mutableStateOf(QuestionType.SINGLE_CHOICE) }
    var categoryId by remember { mutableStateOf("") }
    var difficulty by remember { mutableIntStateOf(2) }
    var stem by remember { mutableStateOf("") }
    var optionsText by remember { mutableStateOf("A. 选项一\nB. 选项二\nC. 选项三\nD. 选项四") }
    var choiceAnswerText by remember { mutableStateOf("A") }
    var answerMode by remember { mutableStateOf(AnswerMode.SINGLE) }
    var booleanAnswer by remember { mutableStateOf(true) }
    var referenceAnswer by remember { mutableStateOf("") }
    var keyPointsText by remember { mutableStateOf("") }
    var explanation by remember { mutableStateOf("") }
    var tagsText by remember { mutableStateOf("") }
    var previewMode by remember { mutableStateOf(false) }

    LaunchedEffect(questionId, categories) {
        if (questionId != null) {
            viewModel.loadQuestion(questionId)?.let { q ->
                type = q.type
                categoryId = q.categoryId
                difficulty = q.difficulty
                stem = q.stem
                optionsText = q.options.orEmpty().joinToString("\n") { "${it.key}. ${it.text}" }
                choiceAnswerText = q.choiceAnswer.orEmpty().joinToString(",")
                answerMode = q.answerMode ?: AnswerMode.SINGLE
                booleanAnswer = q.booleanAnswer ?: true
                referenceAnswer = q.referenceAnswer.orEmpty()
                keyPointsText = q.keyPoints.orEmpty().joinToString("\n")
                explanation = q.explanation.orEmpty()
                tagsText = q.tags.joinToString(",")
            }
        } else if (categoryId.isBlank() && categories.isNotEmpty()) {
            categoryId = categories.firstOrNull { it.parentId != null }?.id ?: categories.first().id
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is QuestionEvent.Saved -> onBack()
                is QuestionEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                else -> Unit
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (questionId == null) "新增题目" else "编辑题目") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(onClick = { previewMode = !previewMode }) {
                        Text(if (previewMode) "编辑" else "预览")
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (previewMode) {
                Text("题干预览", style = MaterialTheme.typography.titleSmall)
                MarkdownText(content = stem.ifBlank { "_（空）_" })
                if (!type.isObjective) {
                    Text("参考答案预览", style = MaterialTheme.typography.titleSmall)
                    MarkdownText(content = referenceAnswer.ifBlank { "_（空）_" })
                }
                if (explanation.isNotBlank()) {
                    Text("解析预览", style = MaterialTheme.typography.titleSmall)
                    MarkdownText(content = explanation)
                }
            } else {
                Text("题型", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    QuestionType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(questionTypeLabel(t)) },
                        )
                    }
                }

                Text("难度", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1 to "简单", 2 to "中等", 3 to "困难").forEach { (d, label) ->
                        FilterChip(selected = difficulty == d, onClick = { difficulty = d }, label = { Text(label) })
                    }
                }

                Text("分类", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.filter { it.parentId != null }.take(12).forEach { c ->
                        FilterChip(
                            selected = categoryId == c.id,
                            onClick = { categoryId = c.id },
                            label = { Text(c.name) },
                        )
                    }
                }

                OutlinedTextField(
                    value = stem,
                    onValueChange = { stem = it },
                    label = { Text("题干（支持 Markdown）") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                )

                if (type.isChoiceType) {
                    if (type == QuestionType.CODE_READING) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = answerMode == AnswerMode.SINGLE,
                                onClick = { answerMode = AnswerMode.SINGLE },
                                label = { Text("单选模式") },
                            )
                            FilterChip(
                                selected = answerMode == AnswerMode.MULTI,
                                onClick = { answerMode = AnswerMode.MULTI },
                                label = { Text("多选模式") },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = optionsText,
                        onValueChange = { optionsText = it },
                        label = { Text("选项（每行一个，格式如 A. 选项内容）") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 4,
                    )
                    OutlinedTextField(
                        value = choiceAnswerText,
                        onValueChange = { choiceAnswerText = it },
                        label = { Text("正确答案（逗号分隔，如 A 或 A,C）") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                } else if (type == QuestionType.TRUE_FALSE) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("正确答案：${if (booleanAnswer) "正确" else "错误"}")
                        Switch(checked = booleanAnswer, onCheckedChange = { booleanAnswer = it })
                    }
                } else {
                    OutlinedTextField(
                        value = referenceAnswer,
                        onValueChange = { referenceAnswer = it },
                        label = { Text("参考答案（Markdown）") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 4,
                    )
                    OutlinedTextField(
                        value = keyPointsText,
                        onValueChange = { keyPointsText = it },
                        label = { Text("评分要点（每行一条）") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                    )
                }

                OutlinedTextField(
                    value = explanation,
                    onValueChange = { explanation = it },
                    label = { Text("解析（可选，Markdown）") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )

                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = { Text("标签（逗号分隔，可选）") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
            }

            Button(
                onClick = {
                    val parsedOptions = if (type.isChoiceType) {
                        optionsText.lines().mapNotNull { line ->
                            val t = line.trim()
                            if (t.length >= 3 && t[1] == '.') {
                                QuestionOption(t.substring(0, 1).uppercase(), t.substring(2).trim())
                            } else null
                        }
                    } else null

                    val parsedChoiceAns = if (type.isChoiceType) {
                        choiceAnswerText.split(",").map { it.trim().uppercase() }.filter { it.isNotEmpty() }
                    } else null

                    val q = Question(
                        id = questionId ?: UUID.randomUUID().toString(),
                        type = type,
                        categoryId = categoryId,
                        difficulty = difficulty,
                        stem = stem.trim(),
                        options = parsedOptions,
                        answerMode = if (type == QuestionType.CODE_READING) answerMode else null,
                        choiceAnswer = parsedChoiceAns,
                        booleanAnswer = if (type == QuestionType.TRUE_FALSE) booleanAnswer else null,
                        referenceAnswer = if (!type.isObjective) referenceAnswer.trim() else null,
                        keyPoints = if (!type.isObjective) keyPointsText.lines().map { it.trim() }.filter { it.isNotEmpty() } else null,
                        explanation = explanation.trim().ifBlank { null },
                        tags = tagsText.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                        source = DataSource.USER,
                    )
                    viewModel.saveQuestion(q)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("保存题目")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorScreen(
    questionId: String,
    onBack: () -> Unit,
    viewModel: QuestionViewModel = hiltViewModel(),
) {
    var content by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf(false) }

    LaunchedEffect(questionId) { content = viewModel.loadNote(questionId) }
    LaunchedEffect(Unit) {
        viewModel.events.collect { if (it is QuestionEvent.Saved) onBack() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("个人笔记") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(onClick = { preview = !preview }) { Text(if (preview) "编辑" else "预览") }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (preview) {
                MarkdownText(content = content.ifBlank { "_（暂无内容）_" }, modifier = Modifier.weight(1f))
            } else {
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("支持 Markdown，清空保存即删除笔记") },
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("取消") }
                Button(onClick = { viewModel.saveNote(questionId, content) }, modifier = Modifier.weight(1f)) { Text("保存") }
            }
        }
    }
}
