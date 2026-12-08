package com.godrill.app.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "godrill_settings")

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class FontScale { SMALL, MEDIUM, LARGE }

@Serializable
data class AppSettings(
    val themeMode: String = ThemeMode.SYSTEM.name,
    val dynamicColor: Boolean = true,
    val fontScale: String = FontScale.MEDIUM.name,
    val sessionSize: Int = 10,
    val dailyReviewLimit: Int = 100,
    val reminderEnabled: Boolean = false,
    val reminderTime: String = "20:00",
    val seedVersion: Int = 0,
    val searchHistory: List<String> = emptyList(),
) {
    val themeModeEnum: ThemeMode
        get() = runCatching { ThemeMode.valueOf(themeMode) }.getOrDefault(ThemeMode.SYSTEM)

    val fontScaleEnum: FontScale
        get() = runCatching { FontScale.valueOf(fontScale) }.getOrDefault(FontScale.MEDIUM)
}

@Singleton
class SettingsDataSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val FONT_SCALE = stringPreferencesKey("font_scale")
        val SESSION_SIZE = intPreferencesKey("session_size")
        val DAILY_REVIEW_LIMIT = intPreferencesKey("daily_review_limit")
        val REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        val REMINDER_TIME = stringPreferencesKey("reminder_time")
        val SEED_VERSION = intPreferencesKey("seed_version")
        val SEARCH_HISTORY = stringPreferencesKey("search_history")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val history = prefs[Keys.SEARCH_HISTORY]?.let { raw ->
            runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
        }.orEmpty()
        AppSettings(
            themeMode = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            fontScale = prefs[Keys.FONT_SCALE] ?: FontScale.MEDIUM.name,
            sessionSize = prefs[Keys.SESSION_SIZE] ?: 10,
            dailyReviewLimit = prefs[Keys.DAILY_REVIEW_LIMIT] ?: 100,
            reminderEnabled = prefs[Keys.REMINDER_ENABLED] ?: false,
            reminderTime = prefs[Keys.REMINDER_TIME] ?: "20:00",
            seedVersion = prefs[Keys.SEED_VERSION] ?: 0,
            searchHistory = history,
        )
    }

    suspend fun getSettings(): AppSettings = settingsFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setFontScale(scale: FontScale) {
        context.settingsDataStore.edit { it[Keys.FONT_SCALE] = scale.name }
    }

    suspend fun setSessionSize(size: Int) {
        context.settingsDataStore.edit { it[Keys.SESSION_SIZE] = size }
    }

    suspend fun setDailyReviewLimit(limit: Int) {
        context.settingsDataStore.edit { it[Keys.DAILY_REVIEW_LIMIT] = limit }
    }

    suspend fun setReminder(enabled: Boolean, time: String) {
        context.settingsDataStore.edit {
            it[Keys.REMINDER_ENABLED] = enabled
            it[Keys.REMINDER_TIME] = time
        }
    }

    suspend fun setSeedVersion(version: Int) {
        context.settingsDataStore.edit { it[Keys.SEED_VERSION] = version }
    }

    suspend fun addSearchHistory(keyword: String) {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) return
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.SEARCH_HISTORY]?.let { raw ->
                runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
            }.orEmpty()
            val updated = (listOf(trimmed) + current.filterNot { it == trimmed }).take(10)
            prefs[Keys.SEARCH_HISTORY] = json.encodeToString(updated)
        }
    }

    suspend fun clearSearchHistory() {
        context.settingsDataStore.edit { it[Keys.SEARCH_HISTORY] = "[]" }
    }

    suspend fun restoreFromBackup(settings: AppSettings) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = settings.themeMode
            prefs[Keys.DYNAMIC_COLOR] = settings.dynamicColor
            prefs[Keys.FONT_SCALE] = settings.fontScale
            prefs[Keys.SESSION_SIZE] = settings.sessionSize
            prefs[Keys.DAILY_REVIEW_LIMIT] = settings.dailyReviewLimit
            prefs[Keys.REMINDER_ENABLED] = settings.reminderEnabled
            prefs[Keys.REMINDER_TIME] = settings.reminderTime
            prefs[Keys.SEED_VERSION] = settings.seedVersion
            prefs[Keys.SEARCH_HISTORY] = json.encodeToString(settings.searchHistory)
        }
    }
}
