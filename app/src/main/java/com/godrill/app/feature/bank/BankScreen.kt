package com.godrill.app.feature.bank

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.godrill.app.core.designsystem.MasteryProgressBar
import com.godrill.app.domain.model.QuestionType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BankScreen(
    onOpenCategory: (String, String) -> Unit,
    onOpenRandomFilter: () -> Unit,
    onOpenSearch: () -> Unit,
    onCreateQuestion: () -> Unit,
    onOpenPractice: (String) -> Unit,
    onOpenCategoryManager: () -> Unit = {},
    viewModel: BankViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    val snackbarHostState = remember { SnackbarHostState() }
    var showAddCategoryDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is BankEvent.OpenPractice -> onOpenPractice(event.sessionId)
                is BankEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("题库", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = onOpenSearch) {
                        Icon(Icons.Default.Search, contentDescription = "搜索")
                    }
                    IconButton(onClick = onOpenCategoryManager) {
                        Icon(Icons.Default.AccountTree, contentDescription = "分类管理")
                    }
                    IconButton(onClick = onCreateQuestion) {
                        Icon(Icons.Default.Add, contentDescription = "新增题目")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(onClick = onOpenRandomFilter, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Shuffle, contentDescription = null)
                        Text(" 随机刷（筛选）")
                    }
                    OutlinedButton(onClick = { showAddCategoryDialog = true }) {
                        Text("+ 分类")
                    }
                }
            }

            items(state.tree, key = { it.category.id }) { node ->
                val isExpanded = expanded[node.category.id] ?: false
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expanded[node.category.id] = !isExpanded },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                                contentDescription = if (isExpanded) "收起" else "展开",
                            )
                            Column(modifier = Modifier.weight(1f).padding(start = 6.dp)) {
                                Text(node.category.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(4.dp))
                                MasteryProgressBar(
                                    mastered = node.mastered,
                                    learning = node.learning,
                                    unlearned = (node.total - node.mastered - node.learning).coerceAtLeast(0),
                                )
                            }
                            Text(
                                text = "${node.mastered + node.learning}/${node.total}",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                            IconButton(onClick = { viewModel.startCategoryPractice(node.category.id, false) }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "顺序刷")
                            }
                        }

                        if (isExpanded) {
                            Spacer(Modifier.height(6.dp))
                            node.children.forEach { child ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenCategory(child.category.id, child.category.name) }
                                        .padding(start = 28.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(child.category.name, style = MaterialTheme.typography.bodyLarge)
                                        Spacer(Modifier.height(2.dp))
                                        MasteryProgressBar(
                                            mastered = child.mastered,
                                            learning = child.learning,
                                            unlearned = (child.total - child.mastered - child.learning).coerceAtLeast(0),
                                        )
                                    }
                                    Text(
                                        text = "${child.mastered + child.learning}/${child.total}",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(start = 10.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showAddCategoryDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCategoryDialog = false },
            title = { Text("新建一级分类") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("分类名称") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.createCategory(null, name)
                    showAddCategoryDialog = false
                }) { Text("创建") }
            },
            dismissButton = {
                TextButton(onClick = { showAddCategoryDialog = false }) { Text("取消") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CategoryQuestionsScreen(
    categoryId: String,
    categoryName: String,
    onBack: () -> Unit,
    onOpenQuestionDetail: (String) -> Unit,
    onOpenPractice: (String) -> Unit,
    viewModel: BankViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedType by remember { mutableStateOf<QuestionType?>(null) }
    var selectedDifficulty by remember { mutableStateOf<Int?>(null) }
    var statusFilter by remember { mutableStateOf("ALL") } // ALL / UNATTEMPTED / WRONG

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            if (event is BankEvent.OpenPractice) onOpenPractice(event.sessionId)
        }
    }

    val filtered = remember(state, categoryId, selectedType, selectedDifficulty, statusFilter) {
        state.questions.filter { q ->
            q.categoryId == categoryId &&
                (selectedType == null || q.type == selectedType) &&
                (selectedDifficulty == null || q.difficulty == selectedDifficulty) &&
                when (statusFilter) {
                    "UNATTEMPTED" -> q.id !in state.attemptedIds
                    "WRONG" -> q.id in state.wrongIds
                    else -> true
                }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(categoryName) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(onClick = { viewModel.startCategoryPractice(categoryId, statusFilter == "UNATTEMPTED") }) {
                        Text("顺序刷")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL" to "全部", "UNATTEMPTED" to "未做", "WRONG" to "做错过").forEach { (key, label) ->
                    FilterChip(
                        selected = statusFilter == key,
                        onClick = { statusFilter = key },
                        label = { Text(label) },
                    )
                }
                listOf(1 to "简单", 2 to "中等", 3 to "困难").forEach { (d, label) ->
                    FilterChip(
                        selected = selectedDifficulty == d,
                        onClick = { selectedDifficulty = if (selectedDifficulty == d) null else d },
                        label = { Text(label) },
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filtered, key = { it.id }) { q ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenQuestionDetail(q.id) },
                    ) {
                        ListItem(
                            headlineContent = {
                                Text(q.stem.replace("\n", " "), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            },
                            supportingContent = {
                                val doneLabel = if (q.id in state.attemptedIds) "已做" else "未做"
                                Text("${questionTypeLabel(q.type)} · ${difficultyLabel(q.difficulty)} · $doneLabel")
                            },
                            trailingContent = {
                                if (q.id in state.favoriteIds) {
                                    Icon(Icons.Default.Star, contentDescription = "已收藏", tint = MaterialTheme.colorScheme.primary)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RandomFilterScreen(
    onBack: () -> Unit,
    onOpenPractice: (String) -> Unit,
    viewModel: BankViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedCategories by remember { mutableStateOf(setOf<String>()) }
    var selectedDifficulties by remember { mutableStateOf(setOf<Int>()) }
    var selectedTypes by remember { mutableStateOf(setOf<QuestionType>()) }
    var onlyUnattempted by remember { mutableStateOf(false) }
    var onlyWrongBefore by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is BankEvent.OpenPractice -> onOpenPractice(event.sessionId)
                is BankEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("随机刷筛选") },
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
            Text("知识领域（不选则全部）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.allCategories.filter { it.parentId == null }.forEach { cat ->
                    FilterChip(
                        selected = cat.id in selectedCategories,
                        onClick = {
                            selectedCategories = if (cat.id in selectedCategories) selectedCategories - cat.id else selectedCategories + cat.id
                        },
                        label = { Text(cat.name) },
                    )
                }
            }

            Text("题型", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuestionType.entries.forEach { t ->
                    FilterChip(
                        selected = t in selectedTypes,
                        onClick = { selectedTypes = if (t in selectedTypes) selectedTypes - t else selectedTypes + t },
                        label = { Text(questionTypeLabel(t)) },
                    )
                }
            }

            Text("难度", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

            Text("状态", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = onlyUnattempted, onClick = { onlyUnattempted = !onlyUnattempted }, label = { Text("只看未做") })
                FilterChip(selected = onlyWrongBefore, onClick = { onlyWrongBefore = !onlyWrongBefore }, label = { Text("只看错题") })
            }

            Button(
                onClick = {
                    viewModel.startRandomPractice(
                        categoryIds = selectedCategories.toList(),
                        difficulties = selectedDifficulties.toList(),
                        types = selectedTypes.toList(),
                        onlyUnattempted = onlyUnattempted,
                        onlyWrongBefore = onlyWrongBefore,
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("开始随机刷题")
            }
        }
    }
}

fun questionTypeLabel(type: QuestionType): String = when (type) {
    QuestionType.SINGLE_CHOICE -> "单选"
    QuestionType.MULTI_CHOICE -> "多选"
    QuestionType.TRUE_FALSE -> "判断"
    QuestionType.CODE_READING -> "代码阅读"
    QuestionType.SHORT_ANSWER -> "问答"
    QuestionType.SCENARIO -> "场景设计"
}

fun difficultyLabel(difficulty: Int): String = when (difficulty) {
    1 -> "简单"
    2 -> "中等"
    else -> "困难"
}
