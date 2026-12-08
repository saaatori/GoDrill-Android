package com.godrill.app.feature.notebook

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.godrill.app.domain.model.PracticeMode
import com.godrill.app.feature.bank.questionTypeLabel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotebookScreen(
    onOpenQuestionDetail: (String) -> Unit,
    onOpenPractice: (String) -> Unit,
    viewModel: NotebookViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("错题本", "收藏", "我的笔记")

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is NotebookEvent.OpenPractice -> onOpenPractice(event.sessionId)
                is NotebookEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("本子", fontWeight = FontWeight.Bold) }) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            SecondaryTabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { index, title ->
                    Tab(selected = selectedTab == index, onClick = { selectedTab = index }, text = { Text(title) })
                }
            }

            when (selectedTab) {
                0 -> {
                    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state.wrongItems.isEmpty()) {
                            Text("错题本为空，继续保持！")
                        } else {
                            Button(
                                onClick = { viewModel.startPractice(PracticeMode.WRONG_BOOK) },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("错题重练（${state.wrongItems.size} 题）") }
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(state.wrongItems, key = { it.question.id }) { row ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth().clickable { onOpenQuestionDetail(row.question.id) },
                                    ) {
                                        ListItem(
                                            headlineContent = { Text(row.question.stem.replace("\n", " "), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                            supportingContent = { Text("错误 ${row.item.wrongCount} 次 · 连续答对 ${row.item.consecutiveCorrect}/3") },
                                            trailingContent = {
                                                IconButton(onClick = { viewModel.removeFromWrongBook(row.question.id) }) {
                                                    Icon(Icons.Default.DeleteOutline, contentDescription = "移出")
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state.favoriteQuestions.isEmpty()) {
                            Text("还没有收藏题目")
                        } else {
                            Button(
                                onClick = { viewModel.startPractice(PracticeMode.FAVORITE) },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("收藏练习（${state.favoriteQuestions.size} 题）") }
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(state.favoriteQuestions, key = { it.id }) { q ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth().clickable { onOpenQuestionDetail(q.id) },
                                    ) {
                                        ListItem(
                                            headlineContent = { Text(q.stem.replace("\n", " "), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                            supportingContent = { Text(questionTypeLabel(q.type)) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state.noteItems.isEmpty()) {
                            Text("还没有个人笔记")
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(state.noteItems, key = { it.question.id }) { row ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth().clickable { onOpenQuestionDetail(row.question.id) },
                                    ) {
                                        ListItem(
                                            headlineContent = { Text(row.question.stem.replace("\n", " "), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            supportingContent = { Text(row.note.content, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
