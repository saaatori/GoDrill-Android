package com.godrill.app.feature.bank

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.godrill.app.domain.model.Category
import com.godrill.app.domain.model.DataSource

/**
 * 分类管理（FR-BANK-05 / FR-BANK-07）：重命名、排序、删除、恢复默认、新建子分类。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryManagerScreen(
    onBack: () -> Unit,
    viewModel: BankViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var renameTarget by remember { mutableStateOf<Category?>(null) }
    var deleteTarget by remember { mutableStateOf<Category?>(null) }
    var restoreTarget by remember { mutableStateOf<Category?>(null) }
    var addChildParent by remember { mutableStateOf<Category?>(null) }
    var showAddTopDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            if (event is BankEvent.ShowMessage) snackbarHostState.showSnackbar(event.message)
        }
    }

    val counts = remember(state.questions) { state.questions.groupingBy { it.categoryId }.eachCount() }
    val tops = state.allCategories.filter { it.parentId == null }
    val childrenByParent = state.allCategories
        .filter { it.parentId != null }
        .groupBy { it.parentId!! }

    fun totalCount(categoryId: String): Int {
        val own = counts[categoryId] ?: 0
        val childSum = childrenByParent[categoryId].orEmpty().sumOf { counts[it.id] ?: 0 }
        return own + childSum
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("分类管理") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { showAddTopDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "新增一级分类")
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
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (top in tops) {
                item(key = top.id) {
                    CategoryRow(
                        name = top.name,
                        count = totalCount(top.id),
                        showModifiedBadge = top.isModified && top.source == DataSource.BUILTIN,
                        isTop = true,
                        onEdit = { renameTarget = top },
                        onMoveUp = { viewModel.moveCategory(top.id, up = true) },
                        onMoveDown = { viewModel.moveCategory(top.id, up = false) },
                        onAddChild = { addChildParent = top },
                        onRestore = { restoreTarget = top },
                        onDelete = { deleteTarget = top },
                    )
                }
                val children = childrenByParent[top.id].orEmpty().sortedBy { it.sortOrder }
                items(children, key = { it.id }) { child ->
                    CategoryRow(
                        name = child.name,
                        count = counts[child.id] ?: 0,
                        showModifiedBadge = child.isModified && child.source == DataSource.BUILTIN,
                        isTop = false,
                        onEdit = { renameTarget = child },
                        onMoveUp = { viewModel.moveCategory(child.id, up = true) },
                        onMoveDown = { viewModel.moveCategory(child.id, up = false) },
                        onAddChild = null,
                        onRestore = { restoreTarget = child },
                        onDelete = { deleteTarget = child },
                    )
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    // 重命名 / 调整排序对话框
    renameTarget?.let { target ->
        var name by remember(target.id) { mutableStateOf(target.name) }
        var orderText by remember(target.id) { mutableStateOf(target.sortOrder.toString()) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("编辑分类") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("分类名称") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = orderText,
                        onValueChange = { orderText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("排序号（同级内从小到大）") },
                        singleLine = true,
                    )
                    if (target.source == DataSource.BUILTIN) {
                        Text(
                            "内置分类修改后将标记为“已修改”，后续种子题库升级不会覆盖你的改动",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.renameCategory(target.id, name, orderText.toIntOrNull() ?: target.sortOrder)
                    renameTarget = null
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("取消") }
            },
        )
    }

    // 新建子分类对话框
    addChildParent?.let { parent ->
        var name by remember(parent.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addChildParent = null },
            title = { Text("在「${parent.name}」下新建子分类") },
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
                    viewModel.createCategory(parent.id, name)
                    addChildParent = null
                }) { Text("创建") }
            },
            dismissButton = {
                TextButton(onClick = { addChildParent = null }) { Text("取消") }
            },
        )
    }

    // 新建一级分类对话框
    if (showAddTopDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddTopDialog = false },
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
                    showAddTopDialog = false
                }) { Text("创建") }
            },
            dismissButton = {
                TextButton(onClick = { showAddTopDialog = false }) { Text("取消") }
            },
        )
    }

    // 删除确认
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("删除分类") },
            text = {
                Text(
                    if ((counts[target.id] ?: 0) > 0) {
                        "该分类下仍有 ${counts[target.id]} 道题目，无法删除。请先将题目迁移到其他分类。"
                    } else {
                        "确定删除「${target.name}」吗？"
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteCategory(target.id)
                        deleteTarget = null
                    },
                    enabled = (counts[target.id] ?: 0) == 0,
                ) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("取消") }
            },
        )
    }

    // 恢复默认确认
    restoreTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { restoreTarget = null },
            title = { Text("恢复默认") },
            text = { Text("将「${target.name}」的名称与排序恢复为内置默认值，并清除“已修改”标记？") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.restoreDefaultCategory(target.id)
                    restoreTarget = null
                }) { Text("恢复") }
            },
            dismissButton = {
                TextButton(onClick = { restoreTarget = null }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun CategoryRow(
    name: String,
    count: Int,
    showModifiedBadge: Boolean,
    isTop: Boolean,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onAddChild: (() -> Unit)?,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 14.dp, top = 10.dp, end = 6.dp, bottom = 4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = name,
                            style = if (isTop) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isTop) FontWeight.SemiBold else null,
                        )
                        if (showModifiedBadge) {
                            AssistChip(onClick = onRestore, label = { Text("已修改") })
                        }
                    }
                    Text(
                        text = "$count 题",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, contentDescription = "编辑") }
                IconButton(onClick = onMoveUp) { Icon(Icons.Default.ArrowUpward, contentDescription = "上移") }
                IconButton(onClick = onMoveDown) { Icon(Icons.Default.ArrowDownward, contentDescription = "下移") }
                if (onAddChild != null) {
                    IconButton(onClick = onAddChild) { Icon(Icons.Default.Add, contentDescription = "新建子分类") }
                }
                IconButton(onClick = onDelete) { Icon(Icons.Default.DeleteOutline, contentDescription = "删除") }
            }
        }
    }
}
