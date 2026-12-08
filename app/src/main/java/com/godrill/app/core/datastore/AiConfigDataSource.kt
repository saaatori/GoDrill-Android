package com.godrill.app.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.godrill.app.core.security.KeystoreCipher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.aiPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "ai_prefs")

data class AiConfig(
    val baseUrl: String = "",
    val model: String = "",
    val apiKey: String = "",
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank()

    val maskedApiKey: String
        get() = when {
            apiKey.isBlank() -> ""
            apiKey.length <= 8 -> "****"
            else -> "${apiKey.take(4)}****${apiKey.takeLast(4)}"
        }
}

@Singleton
class AiConfigDataSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cipher: KeystoreCipher,
) {
    private object Keys {
        val BASE_URL = stringPreferencesKey("ai_base_url")
        val MODEL = stringPreferencesKey("ai_model")
        val API_KEY_ENCRYPTED = stringPreferencesKey("ai_api_key_encrypted")
        val NO_RESPONSE_FORMAT_URLS = stringSetPreferencesKey("ai_no_response_format_urls")
    }

    val configFlow: Flow<AiConfig> = context.aiPrefsDataStore.data.map { prefs ->
        AiConfig(
            baseUrl = prefs[Keys.BASE_URL].orEmpty(),
            model = prefs[Keys.MODEL].orEmpty(),
            apiKey = prefs[Keys.API_KEY_ENCRYPTED]?.let { cipher.decrypt(it) }.orEmpty(),
        )
    }

    suspend fun getConfig(): AiConfig = configFlow.first()

    suspend fun saveConfig(baseUrl: String, model: String, apiKey: String?) {
        val normalizedUrl = baseUrl.trim().trimEnd('/')
        context.aiPrefsDataStore.edit { prefs ->
            prefs[Keys.BASE_URL] = normalizedUrl
            prefs[Keys.MODEL] = model.trim()
            if (apiKey != null) {
                prefs[Keys.API_KEY_ENCRYPTED] = if (apiKey.isBlank()) "" else cipher.encrypt(apiKey.trim())
            }
        }
    }

    suspend fun isResponseFormatUnsupported(baseUrl: String): Boolean {
        val normalized = baseUrl.trim().trimEnd('/')
        val set = context.aiPrefsDataStore.data.first()[Keys.NO_RESPONSE_FORMAT_URLS].orEmpty()
        return normalized in set
    }

    suspend fun markResponseFormatUnsupported(baseUrl: String) {
        val normalized = baseUrl.trim().trimEnd('/')
        context.aiPrefsDataStore.edit { prefs ->
            val current = prefs[Keys.NO_RESPONSE_FORMAT_URLS].orEmpty()
            prefs[Keys.NO_RESPONSE_FORMAT_URLS] = current + normalized
        }
    }
}
