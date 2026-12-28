package com.hinglishflow.android.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "hinglish_flow_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val GEMINI_API_KEY_ENC = stringPreferencesKey("gemini_api_key_enc")
        val GROQ_API_KEY_ENC = stringPreferencesKey("groq_api_key_enc")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val GROQ_MODEL = stringPreferencesKey("groq_model")
        val DEFAULT_TONE = stringPreferencesKey("default_tone")
        val TARGET_LANG = stringPreferencesKey("target_lang")
        val PREFERRED_PROVIDER = stringPreferencesKey("preferred_provider")
        val CACHE_ENABLED = booleanPreferencesKey("cache_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val GEMINI_COOLDOWN_SEC = intPreferencesKey("gemini_cooldown_sec")
        val API_TIMEOUT_SEC = intPreferencesKey("api_timeout_sec")
        val MAX_INPUT_LENGTH = intPreferencesKey("max_input_length")
        val AUTO_COPY = booleanPreferencesKey("auto_copy")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val FLOATING_BUBBLE = booleanPreferencesKey("floating_bubble")
    }

    val configFlow: Flow<AppConfig> = context.settingsDataStore.data.map { prefs ->
        AppConfig(
            geminiApiKey = KeystoreCrypto.decrypt(prefs[Keys.GEMINI_API_KEY_ENC].orEmpty()),
            groqApiKey = KeystoreCrypto.decrypt(prefs[Keys.GROQ_API_KEY_ENC].orEmpty()),
            geminiModel = prefs[Keys.GEMINI_MODEL] ?: AppConfig.DEFAULT_GEMINI_MODEL,
            groqModel = prefs[Keys.GROQ_MODEL] ?: AppConfig.DEFAULT_GROQ_MODEL,
            defaultTone = ToneMode.fromKey(prefs[Keys.DEFAULT_TONE]),
            targetLanguage = TargetLanguage.fromKey(prefs[Keys.TARGET_LANG]),
            preferredProvider = PreferredProvider.fromKey(prefs[Keys.PREFERRED_PROVIDER]),
            cacheEnabled = prefs[Keys.CACHE_ENABLED] ?: true,
            themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE]),
            geminiCooldownSeconds = prefs[Keys.GEMINI_COOLDOWN_SEC] ?: AppConfig.DEFAULT_COOLDOWN_SECONDS,
            apiTimeoutSeconds = prefs[Keys.API_TIMEOUT_SEC] ?: AppConfig.DEFAULT_API_TIMEOUT_SECONDS,
            maxInputLength = prefs[Keys.MAX_INPUT_LENGTH] ?: AppConfig.DEFAULT_MAX_INPUT_LENGTH,
            autoCopyResult = prefs[Keys.AUTO_COPY] ?: true,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            floatingBubbleEnabled = prefs[Keys.FLOATING_BUBBLE] ?: false
        ).normalized()
    }

    suspend fun getConfig(): AppConfig = configFlow.first()

    suspend fun saveConfig(config: AppConfig) {
        val clean = config.normalized()
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.GEMINI_API_KEY_ENC] = KeystoreCrypto.encrypt(clean.geminiApiKey)
            prefs[Keys.GROQ_API_KEY_ENC] = KeystoreCrypto.encrypt(clean.groqApiKey)
            prefs[Keys.GEMINI_MODEL] = clean.geminiModel
            prefs[Keys.GROQ_MODEL] = clean.groqModel
            prefs[Keys.DEFAULT_TONE] = clean.defaultTone.key
            prefs[Keys.TARGET_LANG] = clean.targetLanguage.key
            prefs[Keys.PREFERRED_PROVIDER] = clean.preferredProvider.key
            prefs[Keys.CACHE_ENABLED] = clean.cacheEnabled
            prefs[Keys.THEME_MODE] = clean.themeMode.key
            prefs[Keys.GEMINI_COOLDOWN_SEC] = clean.geminiCooldownSeconds
            prefs[Keys.API_TIMEOUT_SEC] = clean.apiTimeoutSeconds
            prefs[Keys.MAX_INPUT_LENGTH] = clean.maxInputLength
            prefs[Keys.AUTO_COPY] = clean.autoCopyResult
            prefs[Keys.HAPTICS_ENABLED] = clean.hapticsEnabled
            prefs[Keys.FLOATING_BUBBLE] = clean.floatingBubbleEnabled
        }
    }

    suspend fun updateTone(tone: ToneMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_TONE] = tone.key
        }
    }

    suspend fun updateTargetLanguage(language: TargetLanguage) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.TARGET_LANG] = language.key
        }
    }

    suspend fun updatePreferredProvider(provider: PreferredProvider) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.PREFERRED_PROVIDER] = provider.key
        }
    }

    suspend fun updateTheme(themeMode: ThemeMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = themeMode.key
        }
    }

    suspend fun updateFloatingBubble(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.FLOATING_BUBBLE] = enabled
        }
    }
}
