package com.godrill.app.feature.home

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.godrill.app.R
import com.godrill.app.core.designsystem.ContributionHeatmap
import com.godrill.app.domain.model.PracticeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenPractice: (String) -> Unit,
    onOpenRandomFilter: () -> Unit,
    onGoBank: () -> Unit,
    onOpenExamHome: () -> Unit = {},
    onOpenExamTaking: (String) -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is HomeEvent.OpenPractice -> onOpenPractice(event.sessionId)
                is HomeEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.Bold) })
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (state.isImportingSeed) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.home_importing_seed), style = MaterialTheme.typography.titleMedium)
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            // 今日待复习卡片
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${stringResource(R.string.home_due_title)}  ${state.dueCount} 题",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "已复习 ${state.dailyReviewedCount} / 上限 ${state.dailyReviewLimit}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { viewModel.startQuickPractice(PracticeMode.DAILY_REVIEW) }) {
                            Text(stringResource(R.string.home_start_review))
                        }
                        if (state.dueCount == 0 && state.totalQuestions > 0) {
                            FilledTonalButton(onClick = onGoBank) {
                                Text("去题库看看 →")
                            }
                        }
                    }
                }
            }

            // 继续练习卡片
            state.activeSession?.let { session ->
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${stringResource(R.string.home_continue_practice)}：${modeLabel(session.mode)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "进度 ${(session.currentIndex + 1).coerceAtMost(session.questionIds.size)} / ${session.questionIds.size}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Button(onClick = { onOpenPractice(session.id) }) {
                            Text("继续")
                        }
                    }
                }
            }

            // 打卡与热力图
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "🔥 连续打卡 ${state.currentStreak} 天",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    ContributionHeatmap(
                        dailyCounts = state.heatmap,
                        todayLogicalDay = state.todayLogicalDay,
                        weeks = 26,
                    )
                }
            }

            // 快捷入口
            Text("快捷入口", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onOpenRandomFilter,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.home_quick_random))
                }
                FilledTonalButton(
                    onClick = { viewModel.startQuickPractice(PracticeMode.WRONG_BOOK) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.home_quick_wrong))
                }
                FilledTonalButton(
                    onClick = { viewModel.startQuickPractice(PracticeMode.FAVORITE) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.home_quick_favorite))
                }
            }
            OutlinedButton(
                onClick = onOpenExamHome,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("📝 模拟考试（组卷 · 限时 · 成绩）")
            }
        }
    }

    // 有进行中的模拟考试时，进入首页弹窗提示是否继续（杀进程后重启也可恢复）
    val activeExam = state.activeExam
    var examDialogDismissed by remember { mutableStateOf(false) }
    if (activeExam != null && !examDialogDismissed) {
        AlertDialog(
            onDismissRequest = { examDialogDismissed = true },
            title = { Text("有未完成的模拟考试") },
            text = { Text("「${activeExam.title}」正在进行中，是否继续作答？\n（若已超时，进入后将自动交卷）") },
            confirmButton = {
                TextButton(onClick = {
                    examDialogDismissed = true
                    onOpenExamTaking(activeExam.id)
                }) { Text("继续考试") }
            },
            dismissButton = {
                TextButton(onClick = {
                    examDialogDismissed = true
                    viewModel.abandonActiveExam()
                }) { Text("放弃考试") }
            },
        )
    }
}

private fun modeLabel(mode: PracticeMode): String = when (mode) {
    PracticeMode.SEQUENTIAL -> "顺序刷题"
    PracticeMode.RANDOM -> "随机刷题"
    PracticeMode.WRONG_BOOK -> "错题重练"
    PracticeMode.FAVORITE -> "收藏练习"
    PracticeMode.DAILY_REVIEW -> "每日复习"
    PracticeMode.SINGLE -> "单题练习"
}
