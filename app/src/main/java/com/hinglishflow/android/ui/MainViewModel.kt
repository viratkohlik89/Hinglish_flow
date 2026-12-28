package com.hinglishflow.android.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hinglishflow.android.HinglishFlowApp
import com.hinglishflow.android.data.AppConfig
import com.hinglishflow.android.data.PreferredProvider
import com.hinglishflow.android.data.Prompts
import com.hinglishflow.android.data.TargetLanguage
import com.hinglishflow.android.data.ThemeMode
import com.hinglishflow.android.data.ToneMode
import com.hinglishflow.android.engine.DailyUsageSnapshot
import com.hinglishflow.android.engine.ProviderStatus
import com.hinglishflow.android.engine.TranslationResult
import com.hinglishflow.android.service.FloatingBubbleService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class TranslateUiState(
    val inputText: String = "",
    val selectedTone: ToneMode = ToneMode.CASUAL,
    val selectedTargetLanguage: TargetLanguage = TargetLanguage.ENGLISH,
    val detectedForeignLanguage: String? = null,
    val explainInHinglish: Boolean = false,
    val isTranslating: Boolean = false,
    val isConvertingOutput: Boolean = false,
    val result: TranslationResult? = null,
    val resultLanguage: TargetLanguage = TargetLanguage.ENGLISH,
    val errorMessage: String? = null,
    val copiedFlag: Boolean = false,
    val activeProviderLabel: String = "Gemini",
    val isFallbackActive: Boolean = false,
    val configLoaded: Boolean = false,
    val isTestingConnection: Boolean = false,
    val testResults: Map<String, ProviderStatus> = emptyMap(),
    val isRefreshingModels: Boolean = false,
    val geminiModels: List<String> = AppConfig.GEMINI_MODEL_PRESETS,
    val groqModels: List<String> = AppConfig.GROQ_MODEL_PRESETS,
    val usageSnapshot: DailyUsageSnapshot = DailyUsageSnapshot(),
    val cacheEntries: Int = 0,
    val statusBanner: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as HinglishFlowApp

    val config: StateFlow<AppConfig> = app.currentConfig

    private val _uiState = MutableStateFlow(TranslateUiState())
    val uiState: StateFlow<TranslateUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            app.settingsRepository.configFlow.collect { cfg ->
                _uiState.update { prev ->
                    prev.copy(
                        selectedTone = if (!prev.configLoaded) cfg.defaultTone else prev.selectedTone,
                        selectedTargetLanguage = if (!prev.configLoaded) cfg.targetLanguage else prev.selectedTargetLanguage,
                        configLoaded = true,
                        activeProviderLabel = computeProviderLabel(cfg),
                        isFallbackActive = app.translationEngine.isGeminiInCooldown() &&
                            cfg.groqApiKey.isNotBlank() &&
                            cfg.preferredProvider == PreferredProvider.GEMINI,
                        usageSnapshot = app.translationEngine.usageTracker.snapshot(),
                        cacheEntries = app.translationEngine.cache.size()
                    )
                }
            }
        }
    }

    private fun refreshStats() {
        _uiState.update {
            it.copy(
                usageSnapshot = app.translationEngine.usageTracker.snapshot(),
                cacheEntries = app.translationEngine.cache.size()
            )
        }
    }

    private fun computeProviderLabel(cfg: AppConfig): String {
        if (!cfg.hasAnyApiKey) return "Setup Key"
        return when {
            cfg.preferredProvider == PreferredProvider.GROQ && cfg.groqApiKey.isNotBlank() -> "Groq"
            app.translationEngine.isGeminiInCooldown() && cfg.groqApiKey.isNotBlank() -> "Groq"
            cfg.geminiApiKey.isNotBlank() -> "Gemini"
            else -> "Groq"
        }
    }

    fun onInputChange(newText: String) {
        val detected = Prompts.detectForeignScript(newText)
        _uiState.update {
            if (it.inputText == newText) it else it.copy(
                inputText = newText,
                detectedForeignLanguage = detected,
                errorMessage = null,
                copiedFlag = false
            )
        }
    }

    fun onToneSelected(tone: ToneMode) {
        _uiState.update { it.copy(selectedTone = tone, errorMessage = null) }
        viewModelScope.launch {
            app.settingsRepository.updateTone(tone)
        }
    }

    fun onTargetLanguageSelected(language: TargetLanguage) {
        _uiState.update { it.copy(selectedTargetLanguage = language, errorMessage = null) }
        viewModelScope.launch {
            app.settingsRepository.updateTargetLanguage(language)
        }
    }

    fun onExplainLanguageToggle(inHinglish: Boolean) {
        _uiState.update { it.copy(explainInHinglish = inHinglish) }
        if (_uiState.value.detectedForeignLanguage != null && _uiState.value.inputText.isNotBlank()) {
            translate()
        }
    }

    fun onThemeSelected(themeMode: ThemeMode) {
        viewModelScope.launch {
            app.settingsRepository.updateTheme(themeMode)
        }
    }

    fun toggleQuickTheme(currentlyDark: Boolean) {
        onThemeSelected(if (currentlyDark) ThemeMode.LIGHT else ThemeMode.DARK)
    }

    fun clearInput() {
        _uiState.update {
            it.copy(
                inputText = "",
                detectedForeignLanguage = null,
                result = null,
                errorMessage = null,
                copiedFlag = false
            )
        }
    }

    fun pasteFromClipboard() {
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(app)?.toString().orEmpty()
        if (text.isNotBlank()) {
            onInputChange(text)
        } else {
            _uiState.update { it.copy(statusBanner = "Clipboard is empty") }
        }
    }

    fun copyResult(context: Context = app) {
        val translated = _uiState.value.result?.text ?: return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Hinglish Flow Translation", translated))
        _uiState.update { it.copy(copiedFlag = true) }
    }

    fun shareResult(context: Context) {
        val translated = _uiState.value.result?.text ?: return
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, translated)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(sendIntent, "Share message").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    fun translate() {
        val state = _uiState.value
        val cfg = config.value
        if (state.isTranslating) return
        if (!cfg.hasAnyApiKey) {
            _uiState.update { it.copy(errorMessage = "Add a Gemini or Groq API key in Settings first.") }
            return
        }
        if (state.inputText.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Type or paste something first.") }
            return
        }

        _uiState.update { it.copy(isTranslating = true, errorMessage = null, copiedFlag = false) }

        viewModelScope.launch {
            try {
                val res = if (state.detectedForeignLanguage != null) {
                    app.translationEngine.understandForeign(state.inputText, state.explainInHinglish)
                } else {
                    app.translationEngine.translate(
                        text = state.inputText,
                        tone = state.selectedTone,
                        targetLanguage = state.selectedTargetLanguage
                    )
                }
                if (cfg.autoCopyResult) {
                    val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Hinglish Flow Translation", res.text))
                }
                _uiState.update {
                    it.copy(
                        isTranslating = false,
                        result = res,
                        resultLanguage = if (state.detectedForeignLanguage != null) {
                            TargetLanguage.ENGLISH
                        } else {
                            state.selectedTargetLanguage
                        },
                        copiedFlag = cfg.autoCopyResult,
                        activeProviderLabel = when {
                            res.fromCache -> "Cache"
                            res.skipped -> "Local"
                            res.usedFallback -> "${res.provider} Fallback"
                            else -> res.provider
                        },
                        isFallbackActive = res.usedFallback,
                        usageSnapshot = app.translationEngine.usageTracker.snapshot(),
                        cacheEntries = app.translationEngine.cache.size()
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isTranslating = false, errorMessage = e.message ?: "Translation failed.")
                }
            }
        }
    }

    /**
     * 2-step conversion: takes the current English (or translated) output and converts it
     * directly into the chosen language (e.g. English -> Simplified Chinese) ready to send!
     */
    fun convertOutputTo(targetLanguage: TargetLanguage) {
        val currentResult = _uiState.value.result ?: return
        val cfg = config.value
        if (_uiState.value.isConvertingOutput || _uiState.value.isTranslating) return

        _uiState.update { it.copy(isConvertingOutput = true, errorMessage = null, copiedFlag = false) }
        viewModelScope.launch {
            try {
                val res = app.translationEngine.convertToLanguage(
                    text = currentResult.text,
                    targetLanguage = targetLanguage,
                    tone = _uiState.value.selectedTone
                )
                if (cfg.autoCopyResult) {
                    val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Hinglish Flow Translation", res.text))
                }
                _uiState.update {
                    it.copy(
                        isConvertingOutput = false,
                        result = res,
                        resultLanguage = targetLanguage,
                        copiedFlag = cfg.autoCopyResult,
                        usageSnapshot = app.translationEngine.usageTracker.snapshot(),
                        cacheEntries = app.translationEngine.cache.size(),
                        statusBanner = "Converted to ${targetLanguage.promptName}"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isConvertingOutput = false, errorMessage = e.message ?: "Conversion failed.")
                }
            }
        }
    }

    fun clearCache() {
        app.translationEngine.cache.clear()
        refreshStats()
        _uiState.update { it.copy(statusBanner = "Local cache cleared") }
    }

    fun saveSettings(newConfig: AppConfig) {
        viewModelScope.launch {
            app.settingsRepository.saveConfig(newConfig)
            _uiState.update {
                it.copy(
                    selectedTone = newConfig.defaultTone,
                    selectedTargetLanguage = newConfig.targetLanguage,
                    statusBanner = "Saved securely",
                    activeProviderLabel = computeProviderLabel(newConfig)
                )
            }
        }
    }

    fun testConnections(draft: AppConfig) {
        if (_uiState.value.isTestingConnection) return
        _uiState.update { it.copy(isTestingConnection = true, testResults = emptyMap()) }
        viewModelScope.launch {
            val results = app.translationEngine.testProviders(draft)
            val models = app.translationEngine.listProviderModels(draft)
            _uiState.update { prev ->
                prev.copy(
                    isTestingConnection = false,
                    testResults = results,
                    geminiModels = models["Gemini"]?.takeIf { it.isNotEmpty() }
                        ?.let { (listOf(draft.geminiModel) + it).distinct() }
                        ?: prev.geminiModels,
                    groqModels = models["Groq"]?.takeIf { it.isNotEmpty() }
                        ?.let { (listOf(draft.groqModel) + it).distinct() }
                        ?: prev.groqModels
                )
            }
        }
    }

    fun refreshModels(draft: AppConfig) {
        if (_uiState.value.isRefreshingModels) return
        _uiState.update { it.copy(isRefreshingModels = true) }
        viewModelScope.launch {
            val models = app.translationEngine.listProviderModels(draft)
            val gemCount = models["Gemini"]?.size ?: 0
            val groqCount = models["Groq"]?.size ?: 0
            _uiState.update { prev ->
                prev.copy(
                    isRefreshingModels = false,
                    geminiModels = models["Gemini"]?.takeIf { it.isNotEmpty() }
                        ?.let { (listOf(draft.geminiModel) + it).distinct() }
                        ?: prev.geminiModels,
                    groqModels = models["Groq"]?.takeIf { it.isNotEmpty() }
                        ?.let { (listOf(draft.groqModel) + it).distinct() }
                        ?: prev.groqModels,
                    statusBanner = "Loaded $gemCount Gemini · $groqCount Groq models"
                )
            }
        }
    }

    fun setFloatingBubbleEnabled(enabled: Boolean): Boolean {
        if (enabled && !Settings.canDrawOverlays(app)) {
            _uiState.update { it.copy(statusBanner = "Allow 'Display over other apps' first") }
            return false
        }
        viewModelScope.launch {
            app.settingsRepository.updateFloatingBubble(enabled)
        }
        if (enabled) {
            FloatingBubbleService.start(app)
        } else {
            FloatingBubbleService.stop(app)
        }
        return true
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }
}
