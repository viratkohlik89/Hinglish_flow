package com.hinglishflow.android

import com.hinglishflow.android.data.AppConfig
import com.hinglishflow.android.data.PreferredProvider
import com.hinglishflow.android.data.TargetLanguage
import com.hinglishflow.android.data.ToneMode
import com.hinglishflow.android.engine.ProviderStatus
import com.hinglishflow.android.engine.TranslationCache
import com.hinglishflow.android.engine.TranslationEngine
import com.hinglishflow.android.engine.TranslationProvider
import com.hinglishflow.android.engine.UsageTracker
import com.hinglishflow.android.engine.estimateMaxOutputTokens
import com.hinglishflow.android.engine.shouldSkipApiCall
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class CountingFakeProvider(
    override val name: String,
    override val modelName: String,
    override val isConfigured: Boolean = true,
    private val reply: (String) -> String = { "$name:$it" }
) : TranslationProvider {
    var callCount = 0
    var lastMaxTokens: Int? = null

    override suspend fun translate(
        text: String,
        systemPrompt: String,
        timeoutSeconds: Int,
        temperature: Double,
        maxOutputTokens: Int?
    ): String {
        callCount++
        lastMaxTokens = maxOutputTokens
        return reply(text)
    }

    override suspend fun testConnection(timeoutSeconds: Int): ProviderStatus = ProviderStatus(true, "OK")
    override suspend fun listModels(timeoutSeconds: Int): List<String> = emptyList()
}

class TokenSaverTest {

    @Test
    fun shouldSkipEmojisUrlsMentionsAndNumbers() {
        assertTrue(shouldSkipApiCall("😂😂🔥"))
        assertTrue(shouldSkipApiCall("https://example.com/abc"))
        assertTrue(shouldSkipApiCall("@virat"))
        assertTrue(shouldSkipApiCall("123456"))
        assertFalse(shouldSkipApiCall("hlo bhai"))
        assertFalse(shouldSkipApiCall("你好"))
    }

    @Test
    fun cacheSavesApiCallOnRepeatedPhrase() = runTest {
        val gem = CountingFakeProvider("Gemini", AppConfig.DEFAULT_GEMINI_MODEL) { "hey bro" }
        val groq = CountingFakeProvider("Groq", AppConfig.DEFAULT_GROQ_MODEL, isConfigured = false)
        val tracker = UsageTracker { "2026-12-28" }
        val engine = TranslationEngine(
            initialConfig = AppConfig(geminiApiKey = "gem-key", cacheEnabled = true),
            geminiFactory = { gem },
            groqFactory = { groq },
            cache = TranslationCache(maxEntries = 100),
            usageTracker = tracker
        )

        val r1 = engine.translate("hlo bhai", ToneMode.CASUAL, TargetLanguage.ENGLISH)
        val r2 = engine.translate("  HLO   bhai ", ToneMode.CASUAL, TargetLanguage.ENGLISH)

        assertFalse(r1.fromCache)
        assertTrue(r2.fromCache)
        assertEquals("hey bro", r2.text)
        assertEquals(1, gem.callCount)
        assertEquals(1, tracker.snapshot().apiCalls)
        assertEquals(1, tracker.snapshot().cacheHits)
        assertTrue(tracker.snapshot().estTokensSaved > 0)
    }

    @Test
    fun emojiOnlyMessageSkipsApiCompletely() = runTest {
        val gem = CountingFakeProvider("Gemini", AppConfig.DEFAULT_GEMINI_MODEL)
        val tracker = UsageTracker { "2026-12-28" }
        val engine = TranslationEngine(
            initialConfig = AppConfig(geminiApiKey = "gem-key"),
            geminiFactory = { gem },
            groqFactory = { CountingFakeProvider("Groq", AppConfig.DEFAULT_GROQ_MODEL, isConfigured = false) },
            usageTracker = tracker
        )

        val r = engine.translate("😂😂", ToneMode.CASUAL)
        assertTrue(r.skipped)
        assertEquals("😂😂", r.text)
        assertEquals(0, gem.callCount)
        assertEquals(1, tracker.snapshot().skippedCalls)
    }

    @Test
    fun groqPreferredProviderRoutesToGroqFirst() = runTest {
        val gem = CountingFakeProvider("Gemini", AppConfig.DEFAULT_GEMINI_MODEL)
        val groq = CountingFakeProvider("Groq", AppConfig.DEFAULT_GROQ_MODEL) { "hey man" }
        val engine = TranslationEngine(
            initialConfig = AppConfig(
                geminiApiKey = "gem-key",
                groqApiKey = "groq-key",
                preferredProvider = PreferredProvider.GROQ
            ),
            geminiFactory = { gem },
            groqFactory = { groq }
        )

        val res = engine.translate("kya haal h")
        assertEquals("Groq", res.provider)
        assertFalse(res.usedFallback)
        assertEquals(1, groq.callCount)
        assertEquals(0, gem.callCount)
    }

    @Test
    fun foreignUnderstandAndTwoStepConvertWork() = runTest {
        val gem = CountingFakeProvider("Gemini", AppConfig.DEFAULT_GEMINI_MODEL) { "translated" }
        val engine = TranslationEngine(
            initialConfig = AppConfig(geminiApiKey = "gem-key"),
            geminiFactory = { gem },
            groqFactory = { CountingFakeProvider("Groq", AppConfig.DEFAULT_GROQ_MODEL, isConfigured = false) }
        )

        val read = engine.understandForeign("你好，最近怎么样？", explainInHinglish = true)
        assertEquals("Chinese", read.detectedLanguage)
        assertEquals("translated", read.text)

        val converted = engine.convertToLanguage("hey bro how r u", TargetLanguage.CHINESE, ToneMode.CASUAL)
        assertEquals("translated", converted.text)
        assertEquals(2, gem.callCount)
    }

    @Test
    fun outputTokenCapScalesWithInputAndReasoningModel() {
        val gemCap = estimateMaxOutputTokens("hi", "gemini-3.5-flash-lite")
        val groqCap = estimateMaxOutputTokens("hi", "openai/gpt-oss-120b")
        assertTrue(gemCap in 96..512)
        assertTrue(groqCap >= 192)
    }
}
