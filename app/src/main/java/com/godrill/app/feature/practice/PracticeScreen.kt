package com.godrill.app.feature.practice

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.godrill.app.R
import com.godrill.app.core.designsystem.MarkdownText
import com.godrill.app.domain.model.ChoiceResult
import com.godrill.app.domain.model.QuestionType
import com.godrill.app.domain.model.SelfRating
import com.godrill.app.feature.bank.difficultyLabel
import com.godrill.app.feature.bank.questionTypeLabel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PracticeScreen(
    sessionId: String,
    onBack: () -> Unit,
    onOpenNoteEditor: (String) -> Unit,
    onOpenSummary: (String) -> Unit,
    onOpenAiGrading: (Long) -> Unit,
    viewModel: PracticeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(sessionId) {
        viewModel.loadSession(sessionId)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is PracticeEvent.OpenSummary -> onOpenSummary(event.sessionId)
                is PracticeEvent.OpenAiGrading -> onOpenAiGrading(event.gradingId)
                is PracticeEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    val question = state.currentQuestion
    val ansState = question?.let { state.answerStates[it.id] } ?: QuestionAnswerState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (state.questions.isNotEmpty()) {
                            "练习 · ${state.currentIndex + 1}/${state.questions.size}"
                        } else "练习",
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (question != null) {
                        IconButton(onClick = viewModel::toggleFavorite) {
                            Icon(
                                imageVector = if (state.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = "收藏",
                            )
                        }
                        IconButton(onClick = { onOpenNoteEditor(question.id) }) {
                            Icon(Icons.Default.EditNote, contentDescription = "笔记")
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (question != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    OutlinedButton(
                        onClick = { viewModel.moveTo(-1) },
                        enabled = state.currentIndex > 0,
                    ) {
                        Text(stringResource(R.string.action_prev))
                    }
                    val isLast = state.currentIndex == state.questions.lastIndex
                    Button(onClick = { viewModel.moveTo(1) }) {
                        Text(if (isLast) stringResource(R.string.action_finish) else stringResource(R.string.action_next))
                    }
                }
            }
        },
    ) { innerPadding ->
        if (state.isLoading || question == null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
            }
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
                AssistChip(onClick = {}, label = { Text(questionTypeLabel(question.type)) })
                AssistChip(onClick = {}, label = { Text(difficultyLabel(question.difficulty)) })
                if (question.isMultiSelect) {
                    AssistChip(onClick = {}, label = { Text("多选") })
                }
            }

            MarkdownText(content = question.stem)

            if (question.type.isObjective) {
                if (question.type == QuestionType.TRUE_FALSE) {
                    listOf(true to "正确", false to "错误").forEach { (value, label) ->
                        val selected = ansState.selectedBoolean == value
                        val isCorrectOption = ansState.submitted && question.booleanAnswer == value
                        val isWrongSelected = ansState.submitted && selected && question.booleanAnswer != value
                        OptionCard(
                            label = label,
                            selected = selected,
                            isCorrect = isCorrectOption,
                            isWrong = isWrongSelected,
                            onClick = { viewModel.selectBoolean(value) },
                        )
                    }
                } else {
                    question.options.orEmpty().forEach { opt ->
                        val selected = opt.key in ansState.selectedKeys
                        val expectedSet = question.choiceAnswer.orEmpty().toSet()
                        val isCorrectOption = ansState.submitted && opt.key in expectedSet
                        val isWrongSelected = ansState.submitted && selected && opt.key !in expectedSet
                        OptionCard(
                            label = "${opt.key}. ${opt.text}",
                            selected = selected,
                            isCorrect = isCorrectOption,
                            isWrong = isWrongSelected,
                            onClick = { viewModel.selectChoice(opt.key) },
                        )
                    }
                }

                if (!ansState.submitted) {
                    Button(
                        onClick = viewModel::submitObjective,
                        enabled = !ansState.isSubmitting &&
                            (ansState.selectedKeys.isNotEmpty() || ansState.selectedBoolean != null),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.action_submit))
                    }
                } else {
                    val jr = ansState.judgeResult
                    val resultText = when {
                        jr?.isCorrect == true -> "✔ 回答正确"
                        jr?.choiceResult == ChoiceResult.MISSED -> "⚠ 少选（判错）"
                        else -> "✘ 回答错误"
                    }
                    Text(
                        text = resultText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (jr?.isCorrect == true) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error,
                    )
                }
            } else {
                // 主观题（问答 / 场景设计）
                OutlinedTextField(
                    value = ansState.subjectiveText,
                    onValueChange = viewModel::updateSubjectiveText,
                    label = { Text("输入您的作答（可选，最多 4000 字）") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    supportingText = { Text("${ansState.subjectiveText.length} / 4000") },
                )

                if (!ansState.answerRevealed) {
                    Button(
                        onClick = viewModel::revealSubjectiveAnswer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.action_show_answer))
                    }
                } else {
                    HorizontalDivider()
                    Text("参考答案", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    MarkdownText(content = question.referenceAnswer.orEmpty())

                    if (!question.keyPoints.isNullOrEmpty()) {
                        Text("评分要点", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        question.keyPoints.forEach { pt ->
                            Text("• $pt", style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    HorizontalDivider()
                    Text("自评掌握程度", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(
                            SelfRating.FORGOT to stringResource(R.string.rating_forgot),
                            SelfRating.VAGUE to stringResource(R.string.rating_vague),
                            SelfRating.REMEMBERED to stringResource(R.string.rating_remembered),
                            SelfRating.MASTERED to stringResource(R.string.rating_mastered),
                        ).forEach { (rating, label) ->
                            val picked = ansState.selfRating == rating
                            FilledTonalButton(
                                onClick = { viewModel.submitSubjectiveSelfRating(rating) },
                                enabled = (!ansState.submitted && !ansState.isSubmitting) || picked,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(label, maxLines = 1)
                            }
                        }
                    }

                    if (state.aiConfigured && ansState.subjectiveText.isNotBlank()) {
                        Button(
                            onClick = viewModel::requestAiGrading,
                            enabled = !state.isGradingAi,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (state.isGradingAi) {
                                CircularProgressIndicator(modifier = Modifier.height(18.dp), strokeWidth = 2.dp)
                                Text(" AI 评分中…")
                            } else {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null)
                                Text(" ${stringResource(R.string.action_ai_grade)}")
                            }
                        }
                    }
                }
            }

            if (ansState.answerRevealed && !question.explanation.isNullOrBlank()) {
                HorizontalDivider()
                Text("解析", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                MarkdownText(content = question.explanation)
            }

            if (ansState.answerRevealed && state.currentNote.isNotBlank()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text("我的笔记", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        MarkdownText(content = state.currentNote)
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionCard(
    label: String,
    selected: Boolean,
    isCorrect: Boolean,
    isWrong: Boolean,
    onClick: () -> Unit,
) {
    val borderColor = when {
        isCorrect -> Color(0xFF2E7D32)
        isWrong -> MaterialTheme.colorScheme.error
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        border = BorderStroke(if (selected || isCorrect || isWrong) 2.dp else 1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            if (isCorrect) {
                Icon(Icons.Default.CheckCircle, contentDescription = "正确", tint = Color(0xFF2E7D32))
            } else if (isWrong) {
                Icon(Icons.Default.Close, contentDescription = "错误", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryScreen(
    sessionId: String,
    onDone: () -> Unit,
    onOpenQuestionDetail: (String) -> Unit,
    viewModel: PracticeViewModel = hiltViewModel(),
) {
    val state by viewModel.summaryState.collectAsStateWithLifecycle()

    LaunchedEffect(sessionId) {
        viewModel.loadSummary(sessionId)
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("练习小结") }) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("已完成 ${state.attempts.size} 题", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    if (state.objectiveTotal > 0) {
                        val pct = (state.objectiveCorrect * 100) / state.objectiveTotal
                        Text("客观题正确率：$pct%（${state.objectiveCorrect}/${state.objectiveTotal}）")
                    }
                    Text("总用时：${state.totalDurationMs / 1000} 秒")
                }
            }

            if (state.wrongQuestions.isNotEmpty()) {
                Text("本次错题", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                state.wrongQuestions.forEach { q ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenQuestionDetail(q.id) },
                    ) {
                        ListItem(
                            headlineContent = { Text(q.stem.replace("\n", " "), maxLines = 2) },
                            supportingContent = { Text(questionTypeLabel(q.type)) },
                        )
                    }
                }
            }

            Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
                Text("返回")
            }
        }
    }
}
