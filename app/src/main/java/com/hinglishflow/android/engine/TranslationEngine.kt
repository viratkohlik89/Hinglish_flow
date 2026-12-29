package com.hinglishflow.android.engine

import com.hinglishflow.android.data.AppConfig
import com.hinglishflow.android.data.PreferredProvider
import com.hinglishflow.android.data.Prompts
import com.hinglishflow.android.data.TargetLanguage
import com.hinglishflow.android.data.ToneMode
import okhttp3.OkHttpClient
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

class TranslationEngine(
    initialConfig: AppConfig = AppConfig(),
    private val httpClient: OkHttpClient = OkHttpClient(),
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val geminiFactory: ((AppConfig) -> TranslationProvider)? = null,
    private val groqFactory: ((AppConfig) -> TranslationProvider)? = null,
    val cache: TranslationCache = TranslationCache(),
    val usageTracker: UsageTracker = UsageTracker()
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
        val preferGroq = config.preferredProvider == PreferredProvider.GROQ
        if (preferGroq) {
            when {
                canUseGroqLocked() -> "Groq"
                canUseGeminiLocked() -> "Gemini"
                else -> "None"
            }
        } else {
            when {
                canUseGeminiLocked() -> "Gemini"
                canUseGroqLocked() -> "Groq"
                else -> "None"
            }
        }
    }

    private fun canUseGeminiLocked(): Boolean =
        gemini.isConfigured && geminiBadConfigReason == null && !isGeminiInCooldown()

    private fun canUseGroqLocked(): Boolean =
        groq.isConfigured && groqBadConfigReason == null

    /**
     * Primary outgoing rewrite (Hinglish/English -> targetLanguage, default English).
     */
    suspend fun translate(
        text: String,
        tone: ToneMode? = null,
        targetLanguage: TargetLanguage? = null
    ): TranslationResult {
        val snapshotCfg = lock.withLock { config }
        val effectiveTone = tone ?: snapshotCfg.defaultTone
        val effectiveTarget = targetLanguage ?: snapshotCfg.targetLanguage
        val systemPrompt = Prompts.buildSystemPrompt(effectiveTone, effectiveTarget)
        val cacheKey = cache.buildKey(text, effectiveTone.key, effectiveTarget.key)
        return executeWithSavings(
            text = text,
            systemPrompt = systemPrompt,
            temperature = effectiveTone.temperature,
            cacheKey = cacheKey,
            detectedLanguage = null,
            humanizeTone = effectiveTone,
            humanizeLanguage = effectiveTarget
        )
    }

    /**
     * Converts already-rewritten English text into another language (e.g. English -> Chinese).
     */
    suspend fun convertToLanguage(
        text: String,
        targetLanguage: TargetLanguage,
        tone: ToneMode? = null
    ): TranslationResult {
        val snapshotCfg = lock.withLock { config }
        val effectiveTone = tone ?: snapshotCfg.defaultTone
        val systemPrompt = Prompts.buildConvertPrompt(targetLanguage, effectiveTone)
        val cacheKey = cache.buildKey(text, "conv_${effectiveTone.key}", targetLanguage.key)
        return executeWithSavings(
            text = text,
            systemPrompt = systemPrompt,
            temperature = effectiveTone.temperature.coerceAtMost(0.35),
            cacheKey = cacheKey,
            detectedLanguage = null
        )
    }

    /**
     * Translates incoming foreign chat messages (e.g. Chinese -> English or simple Hinglish).
     */
    suspend fun understandForeign(
        text: String,
        explainInHinglish: Boolean = false
    ): TranslationResult {
        val detected = Prompts.detectForeignScript(text)
        val systemPrompt = Prompts.buildUnderstandPrompt(explainInHinglish)
        val targetKey = if (explainInHinglish) "read_hinglish" else "read_en"
        val cacheKey = cache.buildKey(text, "read", targetKey)
        return executeWithSavings(
            text = text,
            systemPrompt = systemPrompt,
            temperature = 0.2,
            cacheKey = cacheKey,
            detectedLanguage = detected
        )
    }

    private suspend fun executeWithSavings(
        text: String,
        systemPrompt: String,
        temperature: Double,
        cacheKey: String,
        detectedLanguage: String?,
        humanizeTone: ToneMode? = null,
        humanizeLanguage: TargetLanguage = TargetLanguage.ENGLISH
    ): TranslationResult {
        if (text.isBlank()) {
            throw InputValidationException("Type or paste a message first.")
        }

        val snapshotCfg = lock.withLock { config }
        if (text.length > snapshotCfg.maxInputLength) {
            throw InputValidationException("Text exceeds ${snapshotCfg.maxInputLength} character limit.")
        }

        // 1. Zero-API pre-flight skip (emojis, numbers, URLs, @mentions)
        if (shouldSkipApiCall(text)) {
            usageTracker.recordSkip(estimateTokens(systemPrompt) + estimateTokens(text))
            return TranslationResult(
                text = text.trim(),
                provider = "Local",
                model = "skip",
                durationMs = 0L,
                skipped = true,
                detectedLanguage = detectedLanguage
            )
        }

        // 2. Local LRU cache lookup (0 API tokens, 0ms)
        if (snapshotCfg.cacheEnabled) {
            val cached = cache.get(cacheKey)
            if (!cached.isNullOrBlank()) {
                usageTracker.recordCacheHit(estimateTokens(systemPrompt) + estimateTokens(text) + estimateTokens(cached))
                return TranslationResult(
                    text = cached,
                    provider = "Cache",
                    model = "local",
                    durationMs = 0L,
                    fromCache = true,
                    detectedLanguage = detectedLanguage
                )
            }
        }

        // 3. Dispatch to ordered providers (respecting PreferredProvider + cooldown + auth suppression)
        val activeGemini: TranslationProvider
        val activeGroq: TranslationProvider
        val order: List<Pair<String, TranslationProvider>>
        var fallbackReason: String? = null

        lock.withLock {
            activeGemini = gemini
            activeGroq = groq
            val canGem = canUseGeminiLocked()
            val canGroq = canUseGroqLocked()
            val preferGroq = snapshotCfg.preferredProvider == PreferredProvider.GROQ

            order = buildList {
                if (preferGroq) {
                    if (canGroq) add("Groq" to activeGroq)
                    if (canGem) add("Gemini" to activeGemini)
                } else {
                    if (canGem) add("Gemini" to activeGemini)
                    if (canGroq) add("Groq" to activeGroq)
                }
            }

            if (!canGem && activeGemini.isConfigured && !preferGroq) {
                fallbackReason = when {
                    isGeminiInCooldown() -> "Gemini in cooldown"
                    geminiBadConfigReason != null -> geminiBadConfigReason
                    else -> null
                }
            }
        }

        val errors = mutableListOf<ProviderException>()
        for ((index, pair) in order.withIndex()) {
            val (providerName, provider) = pair
            val isFallbackAttempt = index > 0 || (fallbackReason != null && providerName == "Groq")
            val start = clockMs()
            try {
                val maxTokens = estimateMaxOutputTokens(text, provider.modelName)
                val rawOut = provider.translate(
                    text = text,
                    systemPrompt = systemPrompt,
                    timeoutSeconds = snapshotCfg.apiTimeoutSeconds,
                    temperature = temperature,
                    maxOutputTokens = maxTokens
                )
                val out = if (humanizeTone != null) {
                    humanizeCasualOutput(rawOut, humanizeTone, humanizeLanguage)
                } else {
                    rawOut
                }
                val elapsed = (clockMs() - start).coerceAtLeast(0L)
                usageTracker.recordApiCall(providerName)
                if (snapshotCfg.cacheEnabled) {
                    cache.put(cacheKey, out)
                }
                return TranslationResult(
                    text = out,
                    provider = providerName,
                    model = provider.modelName,
                    durationMs = elapsed,
                    usedFallback = isFallbackAttempt,
                    fallbackReason = if (isFallbackAttempt) fallbackReason else null,
                    detectedLanguage = detectedLanguage
                )
            } catch (e: ProviderException) {
                errors.add(e)
                lock.withLock {
                    if (providerName == "Gemini") {
                        if (e.category.triggersCooldown) {
                            val baseCd = snapshotCfg.geminiCooldownSeconds.toLong()
                            val effectiveCd = maxOf(baseCd, e.retryAfterSeconds ?: 0L)
                            geminiCooldownUntilMs = clockMs() + (effectiveCd * 1000L)
                        } else if (e.category.indicatesBadConfig) {
                            geminiBadConfigReason = "Gemini ${e.category.key}"
                        }
                    } else if (providerName == "Groq" && e.category.indicatesBadConfig) {
                        groqBadConfigReason = "Groq ${e.category.key}"
                    }
                }
                fallbackReason = e.category.key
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
