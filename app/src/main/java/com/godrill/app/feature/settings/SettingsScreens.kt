package com.godrill.app.feature.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.godrill.app.BuildConfig
import com.godrill.app.core.datastore.FontScale
import com.godrill.app.core.datastore.ThemeMode
import com.godrill.app.core.designsystem.MasteryProgressBar
import com.godrill.app.data.bank.ExportScope
import com.godrill.app.data.bank.ImportConflictPolicy
import com.godrill.app.feature.stats.StatsViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeScreen(
    onOpenStats: () -> Unit,
    onOpenAiConfig: () -> Unit,
    onOpenAiGenerate: () -> Unit = {},
    onOpenExamHome: () -> Unit = {},
    onOpenBackupRestore: () -> Unit,
    onOpenBankImportExport: () -> Unit,
    onOpenHiddenQuestions: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    statsViewModel: StatsViewModel = hiltViewModel(),
) {
    val stats by statsViewModel.stats.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { TopAppBar(title = { Text("我的", fontWeight = FontWeight.Bold) }) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onOpenStats() },
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "已做 ${stats.attemptedQuestions} / ${stats.totalQuestions} · 正确率 ${(stats.objectiveAccuracy * 100).toInt()}%",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    stats.categoryMasteries.take(3).forEach { m ->
                        Text(m.category.name, style = MaterialTheme.typography.bodySmall)
                        MasteryProgressBar(m.mastered, m.learning, m.unlearned)
                    }
                    Text("查看统计详情 >", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column {
                    MeMenuItem("AI 配置", onOpenAiConfig)
                    HorizontalDivider()
                    MeMenuItem("AI 出题与审核", onOpenAiGenerate)
                    HorizontalDivider()
                    MeMenuItem("模拟考试", onOpenExamHome)
                    HorizontalDivider()
                    MeMenuItem("备份与恢复", onOpenBackupRestore)
                    HorizontalDivider()
                    MeMenuItem("题库导入导出", onOpenBankImportExport)
                    HorizontalDivider()
                    MeMenuItem("已隐藏题目", onOpenHiddenQuestions)
                    HorizontalDivider()
                    MeMenuItem("设置", onOpenSettings)
                    HorizontalDivider()
                    MeMenuItem("关于与开源许可", onOpenAbout)
                }
            }
        }
    }
}

@Composable
private fun MeMenuItem(title: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        trailingContent = { Icon(Icons.Default.ChevronRight, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiConfigScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val config by viewModel.aiConfig.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var baseUrl by remember(config.baseUrl) { mutableStateOf(config.baseUrl) }
    var model by remember(config.model) { mutableStateOf(config.model) }
    var apiKeyInput by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AI 配置") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("兼容 OpenAI 协议（POST {baseUrl}/chat/completions）", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text("Base URL（如 https://api.deepseek.com/v1）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text("模型名（如 deepseek-chat）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = { apiKeyInput = it },
                label = {
                    Text(if (config.maskedApiKey.isNotEmpty()) "API Key（已保存：${config.maskedApiKey}，留空保持不变）" else "API Key")
                },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { viewModel.testAiConnection(baseUrl, model, apiKeyInput) },
                    modifier = Modifier.weight(1f),
                ) { Text("测试连接") }
                Button(
                    onClick = {
                        viewModel.saveAiConfig(baseUrl, model, apiKeyInput.ifBlank { null })
                        apiKeyInput = ""
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("保存") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRestoreScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val autoBackups by viewModel.autoBackups.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refreshAutoBackups()
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    val createLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                val content = viewModel.exportBackupJson()
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(content) }
                snackbarHostState.showSnackbar("全量备份已导出")
            }
        }
    }

    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            if (content != null) viewModel.restoreBackupJson(content)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("备份与恢复") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("全量备份包含题目、分类、作答记录、复习状态、错题、收藏、笔记、AI 评分与设置，不包含 API Key。", style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = { createLauncher.launch(viewModel.suggestedBackupFileName()) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("导出全量备份 JSON") }
            OutlinedButton(
                onClick = { openLauncher.launch(arrayOf("application/json", "*/*")) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("从备份文件恢复（覆盖当前数据）") }

            if (autoBackups.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("最近自动备份（恢复前自动生成，最多保留 3 份）", style = MaterialTheme.typography.titleSmall)
                autoBackups.forEach { file ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        ListItem(
                            headlineContent = { Text(file.name) },
                            trailingContent = {
                                TextButton(onClick = { viewModel.restoreAutoBackupFile(file) }) { Text("恢复") }
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BankImportExportScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val preview by viewModel.importPreview.collectAsStateWithLifecycle()
    val topCategories by viewModel.topCategories.collectAsStateWithLifecycle()
    var pendingExportScope by remember { mutableStateOf(ExportScope.ALL) }
    var pendingExportCategoryId by remember { mutableStateOf<String?>(null) }
    var showCategoryPicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.messages.collect { snackbarHostState.showSnackbar(it) } }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            if (content != null) viewModel.previewImportJson(content)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                val content = viewModel.exportBankJson(pendingExportScope, pendingExportCategoryId)
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(content) }
                snackbarHostState.showSnackbar("题库已导出")
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("题库导入导出") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("导入题包 JSON") }

            OutlinedButton(
                onClick = {
                    pendingExportScope = ExportScope.ALL
                    exportLauncher.launch("godrill-bank-all.json")
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("导出全部题目") }

            OutlinedButton(
                onClick = {
                    pendingExportScope = ExportScope.USER_ONLY
                    pendingExportCategoryId = null
                    exportLauncher.launch("godrill-bank-user.json")
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("仅导出自建题目") }

            OutlinedButton(
                onClick = { showCategoryPicker = true },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("按分类导出") }
        }
    }

    if (showCategoryPicker) {
        AlertDialog(
            onDismissRequest = { showCategoryPicker = false },
            title = { Text("选择要导出的一级分类") },
            text = {
                LazyColumn {
                    items(topCategories, key = { it.id }) { category ->
                        ListItem(
                            headlineContent = { Text(category.name) },
                            modifier = Modifier.clickable {
                                pendingExportScope = ExportScope.BY_CATEGORY
                                pendingExportCategoryId = category.id
                                showCategoryPicker = false
                                exportLauncher.launch("godrill-bank-${category.id}.json")
                            },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCategoryPicker = false }) { Text("取消") }
            },
        )
    }

    preview?.let { p ->
        AlertDialog(
            onDismissRequest = viewModel::dismissImportPreview,
            title = { Text(if (p.errors.isEmpty()) "导入预览" else "校验失败（未导入任何题目）") },
            text = {
                if (p.errors.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        p.errors.take(8).forEach { e ->
                            Text("[${e.rule}] ${e.questionId}: ${e.message}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    Text("新增 ${p.newCount} 题，ID 冲突 ${p.conflictCount} 题。如存在冲突，请选择处理方式：")
                }
            },
            confirmButton = {
                if (p.errors.isEmpty()) {
                    Row {
                        if (p.conflictCount > 0) {
                            TextButton(onClick = { viewModel.confirmImport(ImportConflictPolicy.OVERWRITE_ALL) }) { Text("全部覆盖") }
                        }
                        TextButton(onClick = { viewModel.confirmImport(ImportConflictPolicy.SKIP_ALL) }) {
                            Text(if (p.conflictCount > 0) "全部跳过" else "确认导入")
                        }
                    }
                } else {
                    TextButton(onClick = viewModel::dismissImportPreview) { Text("知道了") }
                }
            },
            dismissButton = {
                if (p.errors.isEmpty()) {
                    TextButton(onClick = viewModel::dismissImportPreview) { Text("取消") }
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HiddenQuestionsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val hidden by viewModel.hiddenQuestions.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { viewModel.messages.collect { snackbarHostState.showSnackbar(it) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("已隐藏题目") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        if (hidden.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(innerPadding).padding(16.dp)) {
                Text("没有已隐藏的题目")
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(hidden, key = { it.id }) { q ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        ListItem(
                            headlineContent = { Text(q.stem.replace("\n", " "), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            trailingContent = {
                                TextButton(onClick = { viewModel.restoreHiddenQuestion(q.id) }) { Text("恢复") }
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val notifPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            viewModel.setReminder(true, settings.reminderTime)
        } else {
            viewModel.setReminder(false, settings.reminderTime)
            scope.launch { snackbarHostState.showSnackbar("未授予通知权限，无法开启每日复习提醒") }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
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
            Text("主题", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(ThemeMode.SYSTEM to "跟随系统", ThemeMode.LIGHT to "浅色", ThemeMode.DARK to "深色").forEach { (m, label) ->
                    FilterChip(
                        selected = settings.themeModeEnum == m,
                        onClick = { viewModel.setThemeMode(m) },
                        label = { Text(label) },
                    )
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Material You 动态取色")
                    Switch(checked = settings.dynamicColor, onCheckedChange = viewModel::setDynamicColor)
                }
            }

            Text("题目字号", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(FontScale.SMALL to "小", FontScale.MEDIUM to "中", FontScale.LARGE to "大").forEach { (s, label) ->
                    FilterChip(
                        selected = settings.fontScaleEnum == s,
                        onClick = { viewModel.setFontScale(s) },
                        label = { Text(label) },
                    )
                }
            }

            Text("每组题量", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 20, 50).forEach { count ->
                    FilterChip(
                        selected = settings.sessionSize == count,
                        onClick = { viewModel.setSessionSize(count) },
                        label = { Text("$count 题") },
                    )
                }
            }

            Text("每日复习上限", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30, 50, 100, 200).forEach { limit ->
                    FilterChip(
                        selected = settings.dailyReviewLimit == limit,
                        onClick = { viewModel.setDailyReviewLimit(limit) },
                        label = { Text("$limit 题") },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("每日复习提醒（${settings.reminderTime}）")
                    Text("当天有到期题目时发送通知", style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = settings.reminderEnabled,
                    onCheckedChange = { wantEnable ->
                        if (wantEnable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            viewModel.setReminder(wantEnable, settings.reminderTime)
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("关于与开源许可") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("GoDrill", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("版本：v${BuildConfig.VERSION_NAME}")
            Text("专注 Go 后端面试的纯离线原生 Android 刷题应用。")
            HorizontalDivider()
            Text("代码许可证：Apache-2.0", style = MaterialTheme.typography.bodyMedium)
            Text("内置题库许可证：CC BY-SA 4.0", style = MaterialTheme.typography.bodyMedium)
            Text("主要开源组件：Jetpack Compose、Room、Hilt、Navigation 3、OkHttp、kotlinx.serialization、multiplatform-markdown-renderer。", style = MaterialTheme.typography.bodySmall)
        }
    }
}
