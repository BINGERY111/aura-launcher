package com.auralauncher.ai.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.auralauncher.ai.model.AiConfig
import com.auralauncher.ai.model.LauncherSettings
import com.auralauncher.ai.model.MemoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.auraDataStore: DataStore<Preferences> by preferencesDataStore(name = "aura_launcher_prefs")

class SettingsRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val KEY_SETTINGS = stringPreferencesKey("launcher_settings_json")
    private val KEY_AI_CONFIG = stringPreferencesKey("ai_config_json")
    private val KEY_AI_KEY_ENC = stringPreferencesKey("ai_api_key_encrypted")
    private val KEY_MEMOS = stringPreferencesKey("ai_memos_json")

    private val _settings = MutableStateFlow(LauncherSettings())
    val settings: StateFlow<LauncherSettings> = _settings.asStateFlow()

    private val _aiConfig = MutableStateFlow(AiConfig())
    val aiConfig: StateFlow<AiConfig> = _aiConfig.asStateFlow()

    private val _memos = MutableStateFlow<List<MemoItem>>(emptyList())
    val memos: StateFlow<List<MemoItem>> = _memos.asStateFlow()

    init {
        scope.launch { loadInitial() }
    }

    private suspend fun loadInitial() {
        val prefs = context.auraDataStore.data.first()
        prefs[KEY_SETTINGS]?.let { raw ->
            // Clean migration from v1.0 accessibility swipe actions to safe actions
            val migrated = raw
                .replace("\"LOCK_SCREEN\"", "\"AI_VOICE\"")
                .replace("\"NOTIFICATIONS\"", "\"SEARCH\"")
                .replace("\"QUICK_SETTINGS\"", "\"SETTINGS\"")
            runCatching { json.decodeFromString<LauncherSettings>(migrated) }
                .onSuccess { _settings.value = it }
        }
        val encKey = prefs[KEY_AI_KEY_ENC].orEmpty()
        val decryptedKey = CryptoStorage.decrypt(encKey)
        prefs[KEY_AI_CONFIG]?.let { raw ->
            runCatching { json.decodeFromString<AiConfig>(raw) }
                .onSuccess { cfg ->
                    _aiConfig.value = cfg.copy(apiKey = decryptedKey)
                }
        } ?: run {
            if (decryptedKey.isNotEmpty()) {
                _aiConfig.value = _aiConfig.value.copy(apiKey = decryptedKey)
            }
        }
        prefs[KEY_MEMOS]?.let { raw ->
            runCatching { json.decodeFromString<List<MemoItem>>(raw) }
                .onSuccess { _memos.value = it }
        }
    }

    fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        scope.launch {
            context.auraDataStore.edit { prefs ->
                prefs[KEY_SETTINGS] = json.encodeToString(next)
            }
        }
    }

    fun updateAiConfig(transform: (AiConfig) -> AiConfig) {
        val next = transform(_aiConfig.value)
        _aiConfig.value = next
        scope.launch {
            val safeConfig = next.copy(apiKey = "")
            val encKey = CryptoStorage.encrypt(next.apiKey.trim())
            context.auraDataStore.edit { prefs ->
                prefs[KEY_AI_CONFIG] = json.encodeToString(safeConfig)
                prefs[KEY_AI_KEY_ENC] = encKey
            }
        }
    }

    fun setPrivacyPin(pin: String?) {
        val hash = pin?.takeIf { it.isNotBlank() }?.let { CryptoStorage.sha256(it) }
        updateSettings { it.copy(privacyPinHash = hash) }
    }

    fun verifyPrivacyPin(pin: String): Boolean {
        val expected = _settings.value.privacyPinHash ?: return true
        return CryptoStorage.sha256(pin) == expected
    }

    fun addMemo(title: String, content: String): MemoItem {
        val item = MemoItem(
            id = UUID.randomUUID().toString(),
            title = title.ifBlank { "速记" },
            content = content,
            createdAt = System.currentTimeMillis()
        )
        val next = listOf(item) + _memos.value
        _memos.value = next
        scope.launch {
            context.auraDataStore.edit { prefs ->
                prefs[KEY_MEMOS] = json.encodeToString(next)
            }
        }
        return item
    }

    fun deleteMemo(id: String) {
        val next = _memos.value.filterNot { it.id == id }
        _memos.value = next
        scope.launch {
            context.auraDataStore.edit { prefs ->
                prefs[KEY_MEMOS] = json.encodeToString(next)
            }
        }
    }
}
