package com.godrill.app.feature.aigrading

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.godrill.app.data.repository.PracticeRepository
import com.godrill.app.domain.model.AiGradingRecord
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class AiGradingViewModel @Inject constructor(
    private val practiceRepository: PracticeRepository,
) : ViewModel() {
    suspend fun load(gradingId: Long): AiGradingRecord? = practiceRepository.getAiGrading(gradingId)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiGradingScreen(
    gradingId: Long,
    onBack: () -> Unit,
    viewModel: AiGradingViewModel = hiltViewModel(),
) {
    var record by remember { mutableStateOf<AiGradingRecord?>(null) }
    LaunchedEffect(gradingId) { record = viewModel.load(gradingId) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AI 评分") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { innerPadding ->
        val rec = record ?: return@Scaffold
        val r = rec.result
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("${r.score} / 100", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                    val timeStr = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(rec.createdAt))
                    Text("模型：${rec.model} · $timeStr", style = MaterialTheme.typography.bodySmall)
                }
            }

            if (r.hitPoints.isNotEmpty()) {
                SectionCard("✔ 命中要点", r.hitPoints)
            }
            if (r.missedPoints.isNotEmpty()) {
                SectionCard("✘ 遗漏要点", r.missedPoints)
            }
            if (r.mistakes.isNotEmpty()) {
                SectionCard("⚠ 错误表述", r.mistakes)
            }
            if (r.suggestions.isNotBlank()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("💡 改进建议", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(r.suggestions, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (r.modelAnswer.isNotBlank()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("📄 参考表述", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(r.modelAnswer, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, items: List<String>) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            items.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
        }
    }
}
