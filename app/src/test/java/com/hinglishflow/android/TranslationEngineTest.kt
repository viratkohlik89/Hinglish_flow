package com.hinglishflow.android

import com.hinglishflow.android.data.AppConfig
import com.hinglishflow.android.data.ToneMode
import com.hinglishflow.android.engine.InputValidationException
import com.hinglishflow.android.engine.ProviderErrorCategory
import com.hinglishflow.android.engine.ProviderException
import com.hinglishflow.android.engine.ProviderStatus
import com.hinglishflow.android.engine.TranslationEngine
import com.hinglishflow.android.engine.TranslationProvider
import com.hinglishflow.android.engine.TranslationUnavailableException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeProvider(
    override val name: String,
    override val modelName: String,
    override val isConfigured: Boolean = true
) : TranslationProvider {
    val calls = mutableListOf<Pair<String, String>>()
    val outcomes = ArrayDeque<Any>()

    override suspend fun translate(
        text: String,
        systemPrompt: String,
        timeoutSeconds: Int,
        temperature: Double,
        maxOutputTokens: Int?
    ): String {
        calls.add(text to systemPrompt)
        if (outcomes.isEmpty()) return "$name:$text"
        val next = outcomes.removeFirst()
        if (next is Exception) throw next
        return next as String
    }

    override suspend fun testConnection(timeoutSeconds: Int): ProviderStatus =
        ProviderStatus(isConfigured, if (isConfigured) "OK" else "Missing")

    override suspend fun listModels(timeoutSeconds: Int): List<String> = emptyList()
}

class TranslationEngineTest {

    @Test
    fun geminiSuccessPassesSeparateSystemPrompt() = runTest {
        val gem = FakeProvider("Gemini", AppConfig.DEFAULT_GEMINI_MODEL).apply {
            outcomes.add("Bro, I'm a little busy right now. Let's talk later.")
        }
        val groq = FakeProvider("Groq", AppConfig.DEFAULT_GROQ_MODEL)
        val engine = TranslationEngine(
            initialConfig = AppConfig(geminiApiKey = "gem-key", groqApiKey = "groq-key"),
            geminiFactory = { gem },
            groqFactory = { groq }
        )

        val result = engine.translate("bhai abhi thoda busy hu baad me baat krte h", ToneMode.CASUAL)
        assertEquals("Gemini", result.provider)
        assertFalse(result.usedFallback)
        assertTrue(gem.calls[0].second.contains("Selected Mode: Casual"))
        assertTrue(groq.calls.isEmpty())
    }

    @Test
    fun rateLimitTriggers600sCooldownAndFallsBackToGroq() = runTest {
        var nowMs = 1_000_000L
        val gem = FakeProvider("Gemini", AppConfig.DEFAULT_GEMINI_MODEL).apply {
            outcomes.add(ProviderException("Gemini", ProviderErrorCategory.RATE_LIMIT, "429", retryAfterSeconds = 600L))
        }
        val groq = FakeProvider("Groq", AppConfig.DEFAULT_GROQ_MODEL)
        val engine = TranslationEngine(
            initialConfig = AppConfig(geminiApiKey = "gem-key", groqApiKey = "groq-key", geminiCooldownSeconds = 600),
            clockMs = { nowMs },
            geminiFactory = { gem },
            groqFactory = { groq }
        )

        val r1 = engine.translate("scene kya h")
        assertEquals("Groq", r1.provider)
        assertTrue(r1.usedFallback)
        assertTrue(engine.isGeminiInCooldown())
        assertEquals(1, gem.calls.size)

        // During cooldown, Gemini is skipped
        nowMs += 300_000L
        val r2 = engine.translate("kal milte h")
        assertEquals("Groq", r2.provider)
        assertEquals(1, gem.calls.size)
        assertEquals(2, groq.calls.size)

        // After 600s cooldown expires, Gemini recovers automatically
        nowMs += 300_000L
        assertFalse(engine.isGeminiInCooldown())
        val r3 = engine.translate("tu kha h")
        assertEquals("Gemini", r3.provider)
        assertFalse(r3.usedFallback)
        assertEquals(2, gem.calls.size)
    }

    @Test
    fun invalidAuthSuppressesRepeatedCalls() = runTest {
        val gem = FakeProvider("Gemini", AppConfig.DEFAULT_GEMINI_MODEL).apply {
            outcomes.add(ProviderException("Gemini", ProviderErrorCategory.AUTH_INVALID, "API_KEY_INVALID"))
        }
        val groq = FakeProvider("Groq", AppConfig.DEFAULT_GROQ_MODEL)
        val engine = TranslationEngine(
            initialConfig = AppConfig(geminiApiKey = "bad-key", groqApiKey = "groq-key"),
            geminiFactory = { gem },
            groqFactory = { groq }
        )

        engine.translate("msg 1")
        engine.translate("msg 2")
        assertEquals(1, gem.calls.size)
        assertEquals(2, groq.calls.size)
    }

    @Test(expected = InputValidationException::class)
    fun blankInputIsRejected() = runTest {
        val engine = TranslationEngine(
            initialConfig = AppConfig(geminiApiKey = "gem-key"),
            geminiFactory = { FakeProvider("Gemini", AppConfig.DEFAULT_GEMINI_MODEL) },
            groqFactory = { FakeProvider("Groq", AppConfig.DEFAULT_GROQ_MODEL, isConfigured = false) }
        )
        engine.translate("   \n\t ")
    }

    @Test(expected = TranslationUnavailableException::class)
    fun missingKeysFailsImmediately() = runTest {
        val engine = TranslationEngine(
            initialConfig = AppConfig(),
            geminiFactory = { FakeProvider("Gemini", AppConfig.DEFAULT_GEMINI_MODEL, isConfigured = false) },
            groqFactory = { FakeProvider("Groq", AppConfig.DEFAULT_GROQ_MODEL, isConfigured = false) }
        )
        engine.translate("bhai")
    }
}
