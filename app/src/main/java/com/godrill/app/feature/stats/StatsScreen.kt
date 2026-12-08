package com.godrill.app.feature.stats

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
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.godrill.app.core.designsystem.ContributionHeatmap
import com.godrill.app.core.designsystem.MasteryProgressBar
import com.godrill.app.core.time.LogicalDayProvider
import com.godrill.app.data.repository.OverallStats
import com.godrill.app.data.repository.StatsRepository
import com.godrill.app.data.repository.StreakStats
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class StatsViewModel @Inject constructor(
    statsRepository: StatsRepository,
    val logicalDayProvider: LogicalDayProvider,
) : ViewModel() {
    val stats: StateFlow<OverallStats> = statsRepository.observeOverallStats()
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            OverallStats(0, 0, 0, 0f, 0, StreakStats(0, 0), emptyMap(), emptyList()),
        )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    onBack: () -> Unit,
    viewModel: StatsViewModel = hiltViewModel(),
) {
    val stats by viewModel.stats.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("统计详情") },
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
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("总作答次数：${stats.totalAttempts}", style = MaterialTheme.typography.titleMedium)
                    Text("已做题数：${stats.attemptedQuestions} / ${stats.totalQuestions}")
                    Text("客观题正确率：${(stats.objectiveAccuracy * 100).toInt()}%")
                    Text("今日已作答：${stats.todayAttempts} 次")
                    Text("连续打卡：${stats.streak.currentStreak} 天 · 历史最长：${stats.streak.longestStreak} 天")
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("近一年做题热力图", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    ContributionHeatmap(
                        dailyCounts = stats.heatmap,
                        todayLogicalDay = viewModel.logicalDayProvider.today(),
                        weeks = 52,
                    )
                }
            }

            Text("各知识领域掌握度", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            stats.categoryMasteries.forEach { m ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(m.category.name, fontWeight = FontWeight.Medium)
                            Text("已掌握 ${m.mastered} · 学习中 ${m.learning} · 未学 ${m.unlearned}", style = MaterialTheme.typography.labelSmall)
                        }
                        Spacer(Modifier.height(6.dp))
                        MasteryProgressBar(m.mastered, m.learning, m.unlearned)
                    }
                }
            }
        }
    }
}
