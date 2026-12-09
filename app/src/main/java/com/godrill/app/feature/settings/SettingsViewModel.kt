package com.godrill.app.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.godrill.app.core.datastore.AiConfig
import com.godrill.app.core.datastore.AiConfigDataSource
import com.godrill.app.core.datastore.AppSettings
import com.godrill.app.core.datastore.FontScale
import com.godrill.app.core.datastore.SettingsDataSource
import com.godrill.app.core.datastore.ThemeMode
import com.godrill.app.core.network.AiResult
import com.godrill.app.core.network.OpenAiCompatClient
import com.godrill.app.data.backup.BackupManager
import com.godrill.app.data.bank.BankImportExportManager
import com.godrill.app.data.bank.ExportScope
import com.godrill.app.data.bank.ImportConflictPolicy
import com.godrill.app.data.bank.ImportPreview
import com.godrill.app.data.repository.QuestionRepository
import com.godrill.app.domain.model.Category
import com.godrill.app.domain.model.Question
import com.godrill.app.feature.reminder.ReminderWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsDataSource: SettingsDataSource,
    private val aiConfigDataSource: AiConfigDataSource,
    private val openAiCompatClient: OpenAiCompatClient,
    private val bankImportExportManager: BankImportExportManager,
    private val backupManager: BackupManager,
    private val questionRepository: QuestionRepository,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsDataSource.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val aiConfig: StateFlow<AiConfig> = aiConfigDataSource.configFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AiConfig())

    val hiddenQuestions: StateFlow<List<Question>> = questionRepository.observeHiddenQuestions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val topCategories: StateFlow<List<Category>> = questionRepository.observeCategories()
        .map { categories -> categories.filter { it.parentId == null } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _messages = MutableSharedFlow<String>()
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _importPreview = MutableStateFlow<ImportPreview?>(null)
    val importPreview: StateFlow<ImportPreview?> = _importPreview.asStateFlow()

    private val _autoBackups = MutableStateFlow<List<File>>(emptyList())
    val autoBackups: StateFlow<List<File>> = _autoBackups.asStateFlow()

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsDataSource.setThemeMode(mode) }
    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { settingsDataSource.setDynamicColor(enabled) }
    fun setFontScale(scale: FontScale) = viewModelScope.launch { settingsDataSource.setFontScale(scale) }
    fun setSessionSize(size: Int) = viewModelScope.launch { settingsDataSource.setSessionSize(size) }
    fun setDailyReviewLimit(limit: Int) = viewModelScope.launch { settingsDataSource.setDailyReviewLimit(limit) }

    fun setReminder(enabled: Boolean, time: String) {
        viewModelScope.launch {
            settingsDataSource.setReminder(enabled, time)
            if (enabled) ReminderWorker.schedule(context, time) else ReminderWorker.cancel(context)
        }
    }

    fun saveAiConfig(baseUrl: String, model: String, newApiKey: String?) {
        viewModelScope.launch {
            aiConfigDataSource.saveConfig(baseUrl, model, newApiKey)
            _messages.emit("AI 配置已保存")
        }
    }

    fun testAiConnection(baseUrl: String, model: String, apiKeyInput: String) {
        viewModelScope.launch {
            val current = aiConfigDataSource.getConfig()
            val effectiveKey = apiKeyInput.ifBlank { current.apiKey }
            val cfg = AiConfig(baseUrl.trim().trimEnd('/'), model.trim(), effectiveKey)
            when (val res = openAiCompatClient.testConnection(cfg)) {
                is AiResult.Success -> _messages.emit("连接成功（用时 ${res.data} ms）")
                is AiResult.Error -> _messages.emit(res.message)
            }
        }
    }

    fun previewImportJson(rawJson: String) {
        viewModelScope.launch {
            bankImportExportManager.previewImport(rawJson)
                .onSuccess { _importPreview.value = it }
                .onFailure { _messages.emit(it.message ?: "导入预览失败") }
        }
    }

    fun confirmImport(policy: ImportConflictPolicy) {
        val preview = _importPreview.value ?: return
        viewModelScope.launch {
            val count = bankImportExportManager.applyImport(preview.bank, policy)
            _importPreview.value = null
            _messages.emit("成功导入 $count 道题目")
        }
    }

    fun dismissImportPreview() {
        _importPreview.value = null
    }

    suspend fun exportBankJson(scope: ExportScope, categoryId: String? = null): String =
        bankImportExportManager.exportBank(scope, categoryId)

    fun suggestedBackupFileName(): String = backupManager.suggestedFileName()

    suspend fun exportBackupJson(): String = backupManager.exportBackupJson()

    fun restoreBackupJson(rawJson: String) {
        viewModelScope.launch {
            backupManager.restoreFromJson(rawJson)
                .onSuccess {
                    refreshAutoBackups()
                    _messages.emit("备份已恢复")
                }
                .onFailure { _messages.emit(it.message ?: "恢复失败") }
        }
    }

    fun refreshAutoBackups() {
        _autoBackups.value = backupManager.listAutoBackups()
    }

    fun restoreAutoBackupFile(file: File) {
        viewModelScope.launch {
            val content = runCatching { file.readText() }.getOrNull() ?: return@launch
            // 恢复前同样先自动备份当前数据，保证操作可撤销（FR-DATA-07）
            backupManager.restoreFromJson(content, createAutoBackup = true)
                .onSuccess {
                    refreshAutoBackups()
                    _messages.emit("已从自动备份恢复；恢复前的数据已自动备份，可用于撤销")
                }
                .onFailure { _messages.emit(it.message ?: "恢复失败") }
        }
    }

    fun restoreHiddenQuestion(questionId: String) {
        viewModelScope.launch {
            questionRepository.restoreHiddenQuestion(questionId)
            _messages.emit("已恢复题目")
        }
    }
}
