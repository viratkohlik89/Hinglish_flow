package com.hinglishflow.android.engine

import com.hinglishflow.android.data.AppConfig
import com.hinglishflow.android.data.Prompts
import com.hinglishflow.android.data.ToneMode
import okhttp3.OkHttpClient
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

class TranslationEngine(
    initialConfig: AppConfig = AppConfig(),
    private val httpClient: OkHttpClient = OkHttpClient(),
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val geminiFactory: ((AppConfig) -> TranslationProvider)? = null,
    private val groqFactory: ((AppConfig) -> TranslationProvider)? = null
) {
    private val lock = ReentrantLock()
    private var config: AppConfig = initialConfig.normalized()
    private var gemini: TranslationProvider = buildGemini(config)
    private var groq: TranslationProvider = buildGroq(config)

    private var geminiCooldownUntilMs: Long = 0L
    private var geminiBadConfigReason: String? = null
    private var groqBadConfigReason: String? = null

    private fun buildGemini(cfg: AppConfig): TranslationProvider =
        geminiFactory?.invoke(cfg) ?: GeminiProvider(httpClient, cfg.geminiApiKey, cfg.geminiModel)

    private fun buildGroq(cfg: AppConfig): TranslationProvider =
        groqFactory?.invoke(cfg) ?: GroqProvider(httpClient, cfg.groqApiKey, cfg.groqModel)

    fun updateConfig(newConfig: AppConfig) {
        val clean = newConfig.normalized()
        lock.withLock {
            val old = config
            config = clean
            gemini = buildGemini(clean)
            groq = buildGroq(clean)

            if (clean.geminiApiKey != old.geminiApiKey || clean.geminiModel != old.geminiModel) {
                geminiBadConfigReason = null
                geminiCooldownUntilMs = 0L
            }
            if (clean.groqApiKey != old.groqApiKey || clean.groqModel != old.groqModel) {
                groqBadConfigReason = null
            }
        }
    }

    fun isGeminiInCooldown(): Boolean = lock.withLock {
        val now = clockMs()
        if (geminiCooldownUntilMs <= 0L) return false
        if (now >= geminiCooldownUntilMs) {
            geminiCooldownUntilMs = 0L
            return false
        }
        true
    }

    fun geminiCooldownRemainingSeconds(): Long = lock.withLock {
        if (!isGeminiInCooldown()) return 0L
        ((geminiCooldownUntilMs - clockMs()) / 1000L).coerceAtLeast(0L)
    }

    fun preferredProviderName(): String = lock.withLock {
        when {
            canUseGeminiLocked() -> "Gemini"
            canUseGroqLocked() -> "Groq"
            else -> "None"
        }
    }

    private fun canUseGeminiLocked(): Boolean =
        gemini.isConfigured && geminiBadConfigReason == null && !isGeminiInCooldown()

    private fun canUseGroqLocked(): Boolean =
        groq.isConfigured && groqBadConfigReason == null

    suspend fun translate(text: String, tone: ToneMode? = null): TranslationResult {
        if (text.isBlank()) {
            throw InputValidationException("Type or paste Hinglish text first.")
        }

        val snapshotCfg: AppConfig
        val activeGemini: TranslationProvider
        val activeGroq: TranslationProvider
        val attemptGemini: Boolean
        var usedFallback = false
        var fallbackReason: String? = null

        lock.withLock {
            snapshotCfg = config
            activeGemini = gemini
            activeGroq = groq
            attemptGemini = canUseGeminiLocked()
            if (!attemptGemini && activeGemini.isConfigured) {
                when {
                    isGeminiInCooldown() -> {
                        usedFallback = true
                        fallbackReason = "Gemini in cooldown"
                    }
                    geminiBadConfigReason != null -> {
                        usedFallback = true
                        fallbackReason = geminiBadConfigReason
                    }
                }
            }
        }

        if (text.length > snapshotCfg.maxInputLength) {
            throw InputValidationException("Text exceeds ${snapshotCfg.maxInputLength} character limit.")
        }

        val effectiveTone = tone ?: snapshotCfg.defaultTone
        val systemPrompt = Prompts.buildSystemPrompt(effectiveTone)
        val errors = mutableListOf<ProviderException>()

        // 1. Primary: Gemini
        if (attemptGemini) {
            val start = clockMs()
            try {
                val out = activeGemini.translate(
                    text = text,
                    systemPrompt = systemPrompt,
                    timeoutSeconds = snapshotCfg.apiTimeoutSeconds,
                    temperature = effectiveTone.temperature
                )
                val elapsed = (clockMs() - start).coerceAtLeast(0L)
                return TranslationResult(
                    text = out,
                    provider = "Gemini",
                    model = activeGemini.modelName,
                    durationMs = elapsed,
                    usedFallback = false
                )
            } catch (e: ProviderException) {
                errors.add(e)
                lock.withLock {
                    if (e.category.triggersCooldown) {
                        val baseCd = snapshotCfg.geminiCooldownSeconds.toLong()
                        val effectiveCd = maxOf(baseCd, e.retryAfterSeconds ?: 0L)
                        geminiCooldownUntilMs = clockMs() + (effectiveCd * 1000L)
                    } else if (e.category.indicatesBadConfig) {
                        geminiBadConfigReason = "Gemini ${e.category.key}"
                    }
                }
                usedFallback = true
                fallbackReason = e.category.key
            }
        }

        // 2. Fallback / single-provider Groq
        val attemptGroq = lock.withLock { canUseGroqLocked() }
        if (attemptGroq) {
            val start = clockMs()
            try {
                val out = activeGroq.translate(
                    text = text,
                    systemPrompt = systemPrompt,
                    timeoutSeconds = snapshotCfg.apiTimeoutSeconds,
                    temperature = effectiveTone.temperature
                )
                val elapsed = (clockMs() - start).coerceAtLeast(0L)
                return TranslationResult(
                    text = out,
                    provider = "Groq",
                    model = activeGroq.modelName,
                    durationMs = elapsed,
                    usedFallback = usedFallback,
                    fallbackReason = fallbackReason
                )
            } catch (e: ProviderException) {
                errors.add(e)
                lock.withLock {
                    if (e.category.indicatesBadConfig) {
                        groqBadConfigReason = "Groq ${e.category.key}"
                    }
                }
            }
        }

        if (!activeGemini.isConfigured && !activeGroq.isConfigured) {
            throw TranslationUnavailableException("Add a Gemini or Groq API key in Settings first.")
        }

        val detail = errors.joinToString("; ") { "${it.provider}: ${it.category.key}" }
            .ifBlank {
                listOfNotNull(
                    geminiBadConfigReason,
                    groqBadConfigReason,
                    if (isGeminiInCooldown() && !activeGroq.isConfigured) "Gemini in cooldown" else null
                ).joinToString("; ")
            }
            .ifBlank { "No provider available" }

        throw TranslationUnavailableException("Translation failed ($detail)", errors)
    }

    suspend fun testProviders(draftConfig: AppConfig): Map<String, ProviderStatus> {
        val clean = draftConfig.normalized()
        val g = buildGemini(clean)
        val q = buildGroq(clean)
        return mapOf(
            "Gemini" to if (g.isConfigured) g.testConnection(clean.apiTimeoutSeconds) else ProviderStatus(false, "Not configured"),
            "Groq" to if (q.isConfigured) q.testConnection(clean.apiTimeoutSeconds) else ProviderStatus(false, "Not configured")
        )
    }

    suspend fun listProviderModels(draftConfig: AppConfig): Map<String, List<String>> {
        val clean = draftConfig.normalized()
        val g = buildGemini(clean)
        val q = buildGroq(clean)
        return mapOf(
            "Gemini" to if (g.isConfigured) g.listModels(clean.apiTimeoutSeconds) else emptyList(),
            "Groq" to if (q.isConfigured) q.listModels(clean.apiTimeoutSeconds) else emptyList()
        )
    }
}
