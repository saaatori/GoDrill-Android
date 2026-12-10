package com.godrill.app.feature.exam

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.godrill.app.core.designsystem.MarkdownText
import com.godrill.app.domain.model.QuestionType
import com.godrill.app.feature.bank.difficultyLabel
import com.godrill.app.feature.bank.questionTypeLabel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamHomeScreen(
    onBack: () -> Unit,
    onStartNewExam: () -> Unit,
    onOpenResult: (String) -> Unit,
    viewModel: ExamViewModel = hiltViewModel(),
) {
    val history by viewModel.examHistory.collectAsStateWithLifecycle(initialValue = emptyList())
    val finished = history.filter { it.status == "FINISHED" }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("模拟考试") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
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
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("随机组卷 · 限时作答 · 交卷出成绩", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("仅客观题（单选/多选/判断/代码阅读）；考试中不显示对错，交卷判分后统一联动复习与错题本", style = MaterialTheme.typography.bodySmall)
                }
            }
            Button(onClick = onStartNewExam, modifier = Modifier.fillMaxWidth()) {
                Text("开始新考试")
            }

            if (finished.isNotEmpty()) {
                Text("历史成绩", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(finished, key = { it.id }) { exam ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenResult(exam.id) },
                        ) {
                            ListItem(
                                headlineContent = { Text("${exam.score} 分 · 答对 ${exam.correctCount}/${exam.totalCount}") },
                                supportingContent = {
                                    val date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                                        .format(Date(exam.finishedAt ?: exam.startedAt))
                                    Text("${exam.title} · $date")
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExamSetupScreen(
    onBack: () -> Unit,
    onOpenTaking: (String) -> Unit = {},
    viewModel: ExamViewModel = hiltViewModel(),
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var questionCount by remember { mutableIntStateOf(20) }
    var secondsPerQuestion by remember { mutableIntStateOf(60) }
    var selectedDifficulties by remember { mutableStateOf(setOf<Int>()) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ExamEvent.OpenTaking -> onOpenTaking(event.examId)
                is ExamEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                else -> Unit
            }
        }
    }

    // 分类筛选读取题库数据
    val bankViewModel: com.godrill.app.feature.bank.BankViewModel = hiltViewModel()
    val bankState by bankViewModel.uiState.collectAsStateWithLifecycle()
    var selectedCategories by remember { mutableStateOf(setOf<String>()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("组卷设置") },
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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("题量", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 20, 50).forEach { c ->
                    FilterChip(
                        selected = questionCount == c,
                        onClick = { questionCount = c },
                        label = { Text("$c 题") },
                    )
                }
            }

            Text("每题作答时间（总时长 = 题量 × 每题时间）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30, 60, 90).forEach { s ->
                    FilterChip(
                        selected = secondsPerQuestion == s,
                        onClick = { secondsPerQuestion = s },
                        label = { Text("${s}s") },
                    )
                }
            }

            Text("难度（不选则全部）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1 to "简单", 2 to "中等", 3 to "困难").forEach { (d, label) ->
                    FilterChip(
                        selected = d in selectedDifficulties,
                        onClick = {
                            selectedDifficulties = if (d in selectedDifficulties) selectedDifficulties - d else selectedDifficulties + d
                        },
                        label = { Text(label) },
                    )
                }
            }

            Text("知识领域（不选则全部）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                bankState.allCategories.filter { it.parentId == null }.forEach { cat ->
                    FilterChip(
                        selected = cat.id in selectedCategories,
                        onClick = {
                            selectedCategories = if (cat.id in selectedCategories) selectedCategories - cat.id else selectedCategories + cat.id
                        },
                        label = { Text(cat.name) },
                    )
                }
            }

            Text(
                "预计时长：${questionCount * secondsPerQuestion / 60} 分钟",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )

            Button(
                onClick = {
                    viewModel.buildExam(questionCount, selectedCategories.toList(), selectedDifficulties.toList(), secondsPerQuestion)
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("开始考试") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamTakingScreen(
    examId: String,
    onBack: () -> Unit,
    onFinished: (String) -> Unit,
    viewModel: ExamViewModel = hiltViewModel(),
) {
    val state by viewModel.takingState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showSubmitDialog by remember { mutableStateOf(false) }
    var showAbandonDialog by remember { mutableStateOf(false) }

    LaunchedEffect(examId) { viewModel.loadExam(examId) }
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ExamEvent.OpenResult -> onFinished(event.examId)
                is ExamEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is ExamEvent.Back -> onBack()
                else -> Unit
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { }
    }

    val q = state.currentQuestion
    val timerColor = if (state.remainingSec <= 60) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(if (state.questions.isNotEmpty()) "考试 · ${state.currentIndex + 1}/${state.questions.size}" else "考试")
                },
                navigationIcon = {
                    IconButton(onClick = { showAbandonDialog = true }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "退出考试")
                    }
                },
                actions = {
                    Text(
                        text = formatDuration(state.remainingSec),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = timerColor,
                        modifier = Modifier.padding(end = 16.dp),
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (q != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { viewModel.moveTo(-1) },
                        enabled = state.currentIndex > 0,
                        modifier = Modifier.weight(1f),
                    ) { Text("上一题") }
                    OutlinedButton(
                        onClick = { viewModel.moveTo(1) },
                        enabled = state.currentIndex < state.questions.lastIndex,
                        modifier = Modifier.weight(1f),
                    ) { Text("下一题") }
                    Button(
                        onClick = { showSubmitDialog = true },
                        enabled = !state.isSubmitting,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (state.isSubmitting) {
                            CircularProgressIndicator(modifier = Modifier.height(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text("交卷")
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        if (state.isLoading || q == null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { CircularProgressIndicator() }
            return@Scaffold
        }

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
                if (q.isMultiSelect) AssistChip(onClick = {}, label = { Text("多选") })
            }

            MarkdownText(content = q.stem)

            if (q.type == QuestionType.TRUE_FALSE) {
                listOf(true to "正确", false to "错误").forEach { (value, label) ->
                    ExamOptionCard(
                        label = label,
                        selected = state.selectedBoolean[q.id] == value,
                        onClick = { viewModel.selectBoolean(value) },
                    )
                }
            } else {
                q.options.orEmpty().forEach { opt ->
                    ExamOptionCard(
                        label = "${opt.key}. ${opt.text}",
                        selected = opt.key in (state.selectedKeys[q.id].orEmpty()),
                        onClick = { viewModel.selectChoice(opt.key) },
                    )
                }
            }
            Text(
                "已答 ${state.answeredCount} / ${state.questions.size}（可随时返回修改）",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showSubmitDialog) {
        val unanswered = (state.questions.size - state.answeredCount).coerceAtLeast(0)
        AlertDialog(
            onDismissRequest = { showSubmitDialog = false },
            title = { Text("确认交卷？") },
            text = {
                Text(
                    if (unanswered > 0) "还有 $unanswered 题未作答，未作答按错误计入成绩。"
                    else "全部题目已作答，交卷后立即判分。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showSubmitDialog = false
                    viewModel.submitExam()
                }) { Text("交卷") }
            },
            dismissButton = {
                TextButton(onClick = { showSubmitDialog = false }) { Text("继续作答") }
            },
        )
    }

    if (showAbandonDialog) {
        AlertDialog(
            onDismissRequest = { showAbandonDialog = false },
            title = { Text("放弃本次考试？") },
            text = { Text("放弃后不记录成绩，也不产生任何作答记录。") },
            confirmButton = {
                TextButton(onClick = {
                    showAbandonDialog = false
                    viewModel.abandonExam(onDone = onBack)
                }) { Text("放弃") }
            },
            dismissButton = {
                TextButton(onClick = { showAbandonDialog = false }) { Text("继续考试") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamResultScreen(
    examId: String,
    onBack: () -> Unit,
    onOpenQuestionDetail: (String) -> Unit,
    viewModel: ExamViewModel = hiltViewModel(),
) {
    val state by viewModel.resultState.collectAsStateWithLifecycle()
    LaunchedEffect(examId) { viewModel.loadResult(examId) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("考试成绩") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { innerPadding ->
        if (state.isLoading) {
            Column(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { CircularProgressIndicator() }
            return@Scaffold
        }
        val exam = state.exam ?: return@Scaffold

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("${exam.score}", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                        Text("答对 ${exam.correctCount} / ${exam.totalCount} 题", style = MaterialTheme.typography.titleMedium)
                        val duration = ((exam.finishedAt ?: exam.startedAt) - exam.startedAt) / 1000
                        Text("用时 ${duration / 60} 分 ${duration % 60} 秒", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            item { Text("逐题回顾", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }

            items(state.questions, key = { it.id }) { q ->
                val correct = state.correctByQuestion[q.id]
                val (icon, label, color) = when (correct) {
                    true -> Triple("✔", "答对", Color(0xFF2E7D32))
                    false -> Triple("✘", "答错", MaterialTheme.colorScheme.error)
                    null -> Triple("—", "未作答", MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenQuestionDetail(q.id) },
                ) {
                    ListItem(
                        headlineContent = {
                            Text(q.stem.replace("\n", " "), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        },
                        supportingContent = { Text("${questionTypeLabel(q.type)} · ${difficultyLabel(q.difficulty)}") },
                        leadingContent = { Text(icon, color = color, fontWeight = FontWeight.Bold) },
                        trailingContent = { Text(label, color = color, style = MaterialTheme.typography.labelMedium) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ExamOptionCard(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            text = label,
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.SemiBold else null,
        )
    }
}

private fun formatDuration(totalSec: Int): String {
    val m = totalSec / 60
    val s = totalSec % 60
    return "%02d:%02d".format(m, s)
}
