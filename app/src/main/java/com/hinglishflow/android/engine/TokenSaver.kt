package com.hinglishflow.android.engine

import java.text.SimpleDateFormat
import java.util.Date
import java.util.LinkedHashMap
import java.util.Locale
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

private val URL_ONLY_REGEX = Regex("^\\s*(https?://\\S+|www\\.\\S+)\\s*$", RegexOption.IGNORE_CASE)
private val MENTION_ONLY_REGEX = Regex("^\\s*@\\w+\\s*$")
private val HAS_LETTER_OR_SCRIPT_REGEX = Regex("\\p{L}")

/**
 * Returns true when sending the text to an AI API would waste tokens
 * (pure emojis, numbers, punctuation, URLs, or single @mentions).
 */
fun shouldSkipApiCall(text: String): Boolean {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return true
    if (URL_ONLY_REGEX.matches(trimmed)) return true
    if (MENTION_ONLY_REGEX.matches(trimmed)) return true
    // Skip if text has zero letters in any script (e.g., emojis, numbers, symbols only)
    return !HAS_LETTER_OR_SCRIPT_REGEX.containsMatchIn(trimmed)
}

/**
 * Tight output token cap scaled to input length so models never ramble and burn free quota.
 * Reasoning models (gpt-oss) get a slightly higher floor so thinking never truncates output.
 */
fun estimateMaxOutputTokens(inputText: String, modelName: String): Int {
    val len = inputText.trim().length
    val base = (len * 2).coerceIn(96, 512)
    return if (modelName.lowercase(Locale.ROOT).contains("gpt-oss")) {
        base.coerceAtLeast(192).coerceAtMost(640)
    } else {
        base
    }
}

/**
 * Approximate input token count (~4 chars/token) for local quota-savings display.
 */
fun estimateTokens(text: String): Int = ((text.length + 3) / 4).coerceAtLeast(1)

/**
 * Lightweight bounded in-memory LRU cache saving API calls on repeated chat phrases.
 */
class TranslationCache(private val maxEntries: Int = 300) {
    private val lock = ReentrantLock()
    private val store = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
            return size > maxEntries
        }
    }

    fun buildKey(text: String, modeKey: String, targetKey: String): String {
        val normalized = text.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
        return "$modeKey|$targetKey|$normalized"
    }

    fun get(key: String): String? = lock.withLock { store[key] }

    fun put(key: String, value: String) {
        if (value.isBlank()) return
        lock.withLock { store[key] = value }
    }

    fun clear() = lock.withLock { store.clear() }

    fun size(): Int = lock.withLock { store.size }
}

data class DailyUsageSnapshot(
    val dayKey: String = "",
    val apiCalls: Int = 0,
    val cacheHits: Int = 0,
    val skippedCalls: Int = 0,
    val geminiCalls: Int = 0,
    val groqCalls: Int = 0,
    val estTokensSaved: Int = 0
)

/**
 * Tracks daily local API & token-savings counters (no message text is ever stored).
 */
class UsageTracker(private val dayProvider: () -> String = ::todayKey) {
    private val lock = ReentrantLock()
    private var current = DailyUsageSnapshot(dayKey = dayProvider())

    private fun rollIfNewDayLocked() {
        val today = dayProvider()
        if (current.dayKey != today) {
            current = DailyUsageSnapshot(dayKey = today)
        }
    }

    fun recordApiCall(provider: String) = lock.withLock {
        rollIfNewDayLocked()
        current = when (provider) {
            "Gemini" -> current.copy(apiCalls = current.apiCalls + 1, geminiCalls = current.geminiCalls + 1)
            "Groq" -> current.copy(apiCalls = current.apiCalls + 1, groqCalls = current.groqCalls + 1)
            else -> current.copy(apiCalls = current.apiCalls + 1)
        }
    }

    fun recordCacheHit(savedTokens: Int) = lock.withLock {
        rollIfNewDayLocked()
        current = current.copy(
            cacheHits = current.cacheHits + 1,
            estTokensSaved = current.estTokensSaved + savedTokens.coerceAtLeast(1)
        )
    }

    fun recordSkip(savedTokens: Int) = lock.withLock {
        rollIfNewDayLocked()
        current = current.copy(
            skippedCalls = current.skippedCalls + 1,
            estTokensSaved = current.estTokensSaved + savedTokens.coerceAtLeast(1)
        )
    }

    fun snapshot(): DailyUsageSnapshot = lock.withLock {
        rollIfNewDayLocked()
        current
    }

    fun reset() = lock.withLock {
        current = DailyUsageSnapshot(dayKey = dayProvider())
    }

    companion object {
        private fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
}
