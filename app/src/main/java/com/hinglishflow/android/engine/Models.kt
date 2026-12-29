package com.hinglishflow.android.engine

import com.hinglishflow.android.data.TargetLanguage
import com.hinglishflow.android.data.ToneMode
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

enum class ProviderErrorCategory(val key: String) {
    RATE_LIMIT("rate_limit"),
    QUOTA_EXHAUSTED("quota_exhausted"),
    AUTH_INVALID("auth_invalid"),
    MODEL_UNSUPPORTED("model_unsupported"),
    TIMEOUT("timeout"),
    NETWORK("network"),
    SERVER_ERROR("server_error"),
    EMPTY_RESPONSE("empty_response"),
    UNKNOWN("unknown");

    val triggersCooldown: Boolean
        get() = this == RATE_LIMIT || this == QUOTA_EXHAUSTED

    val indicatesBadConfig: Boolean
        get() = this == AUTH_INVALID || this == MODEL_UNSUPPORTED
}

class ProviderException(
    val provider: String,
    val category: ProviderErrorCategory,
    message: String,
    val retryAfterSeconds: Long? = null,
    val statusCode: Int? = null
) : Exception("[$provider] ${category.key}: ${redactSecrets(message)}")

class InputValidationException(message: String) : Exception(message)

class TranslationUnavailableException(
    message: String,
    val errors: List<ProviderException> = emptyList()
) : Exception(redactSecrets(message))

data class TranslationResult(
    val text: String,
    val provider: String,
    val model: String,
    val durationMs: Long,
    val usedFallback: Boolean = false,
    val fallbackReason: String? = null,
    val fromCache: Boolean = false,
    val skipped: Boolean = false,
    val detectedLanguage: String? = null
)

data class ProviderStatus(
    val ok: Boolean,
    val message: String
)

interface TranslationProvider {
    val name: String
    val isConfigured: Boolean
    val modelName: String

    suspend fun translate(
        text: String,
        systemPrompt: String,
        timeoutSeconds: Int,
        temperature: Double = 0.2,
        maxOutputTokens: Int? = null
    ): String
    suspend fun testConnection(timeoutSeconds: Int): ProviderStatus
    suspend fun listModels(timeoutSeconds: Int): List<String>
}

private val SECRET_REGEXES = listOf(
    Regex("AIza[0-9A-Za-z\\-_]{20,}"),
    Regex("gsk_[0-9A-Za-z]{20,}")
)

fun redactSecrets(raw: String): String {
    var out = raw
    for (regex in SECRET_REGEXES) {
        out = regex.replace(out, "[REDACTED]")
    }
    return out
}

fun cleanModelOutput(rawOutput: String?, sourceText: String): String {
    if (rawOutput.isNullOrBlank()) return ""
    var text = rawOutput.trim()
    if (text.isEmpty()) return ""

    if (!sourceText.contains("```") && text.startsWith("```") && text.endsWith("```")) {
        val lines = text.lines()
        if (lines.size >= 3 && lines.first().startsWith("```") && lines.last().trim() == "```") {
            val inner = lines.subList(1, lines.size - 1).joinToString("\n").trim()
            if (inner.isNotEmpty()) {
                text = inner
            }
        }
    }
    return text
}

private val URL_PROTECT_REGEX = Regex("https?://\\S+|www\\.\\S+", RegexOption.IGNORE_CASE)
private val HUMAN_CASUAL_MODES = setOf(
    ToneMode.CASUAL,
    ToneMode.CHILL,
    ToneMode.FLIRTY,
    ToneMode.FUNNY,
    ToneMode.SHORT
)

/**
 * Deterministic post-processor so Casual/human English chat modes NEVER output
 * robotic AI commas, semicolons, em-dashes, or stiff trailing periods.
 * Preserves numbers (5,000), URLs, ellipses (...), ? and !, and leaves Polite/Pro/Fix
 * and non-English scripts untouched.
 */
fun humanizeCasualOutput(
    text: String,
    tone: ToneMode,
    targetLanguage: TargetLanguage = TargetLanguage.ENGLISH
): String {
    if (text.isBlank()) return text
    if (targetLanguage != TargetLanguage.ENGLISH || tone !in HUMAN_CASUAL_MODES) return text

    // Temporarily mask URLs so dots/commas inside links stay untouched
    val urls = mutableListOf<String>()
    var working = URL_PROTECT_REGEX.replace(text) { match ->
        val token = "\u0000URL${urls.size}\u0000"
        urls.add(match.value)
        token
    }

    // Replace AI-style em/en dashes and semicolons with natural spaces
    working = working.replace(Regex("\\s*[—–;]\\s*"), " ")

    // Remove commas EXCEPT between digits (e.g., 5,000 / 1,200.50); prevent gluing words like "a,b"
    working = working.replace(Regex("(?<=\\d),(?=\\d)"), "\u0000NUMCOMMA\u0000")
    working = working.replace(Regex(",\\s*"), " ")
    working = working.replace("\u0000NUMCOMMA\u0000", ",")

    // Strip a single stiff trailing period on chat lines (keep ..., ?, !, dotted abbrevs like p.m./a.m.)
    working = working.lines().joinToString("\n") { line ->
        var cleaned = line.replace(Regex("[ \\t]{2,}"), " ").trim()
        if (cleaned.endsWith(".") && !cleaned.endsWith("..") && !cleaned.matches(Regex(".*\\.[a-zA-Z]\\.$"))) {
            cleaned = cleaned.dropLast(1).trimEnd()
        }
        cleaned
    }.trim()

    // Restore masked URLs
    urls.forEachIndexed { idx, originalUrl ->
        working = working.replace("\u0000URL$idx\u0000", originalUrl)
    }
    return working
}

fun parseRetryAfterSeconds(headerValue: String?): Long? {
    val raw = headerValue?.trim().orEmpty()
    if (raw.isEmpty()) return null
    raw.toLongOrNull()?.let { return it.coerceAtLeast(0L) }
    raw.toDoubleOrNull()?.let { return it.toLong().coerceAtLeast(0L) }

    return try {
        val format = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("GMT")
        }
        val parsed = format.parse(raw) ?: return null
        ((parsed.time - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
    } catch (_: Exception) {
        null
    }
}

fun classifyHttpError(statusCode: Int?, bodyMessage: String): ProviderErrorCategory {
    val low = bodyMessage.lowercase(Locale.ROOT)
    if (statusCode == 401 || statusCode == 403 ||
        low.contains("invalid api key") ||
        low.contains("api_key_invalid") ||
        low.contains("api key not valid") ||
        low.contains("unauthorized") ||
        low.contains("permission denied")
    ) {
        return ProviderErrorCategory.AUTH_INVALID
    }
    if (statusCode == 404 ||
        low.contains("model_not_found") ||
        low.contains("model not found") ||
        low.contains("no longer available") ||
        low.contains("does not exist") ||
        low.contains("decommissioned")
    ) {
        return ProviderErrorCategory.MODEL_UNSUPPORTED
    }
    if (statusCode == 429 || low.contains("resource_exhausted") || low.contains("rate limit") || low.contains("too many requests")) {
        return if (low.contains("quota") || low.contains("billing") || low.contains("exceeded your current quota")) {
            ProviderErrorCategory.QUOTA_EXHAUSTED
        } else {
            ProviderErrorCategory.RATE_LIMIT
        }
    }
    if (low.contains("timeout") || low.contains("timed out") || low.contains("deadline")) {
        return ProviderErrorCategory.TIMEOUT
    }
    if (statusCode != null && statusCode in 500..599) {
        return ProviderErrorCategory.SERVER_ERROR
    }
    if (low.contains("connect") || low.contains("dns") || low.contains("unable to resolve host") || low.contains("network")) {
        return ProviderErrorCategory.NETWORK
    }
    return ProviderErrorCategory.UNKNOWN
}
