package com.hinglishflow.android

import com.hinglishflow.android.data.AppConfig
import com.hinglishflow.android.data.Prompts
import com.hinglishflow.android.data.TargetLanguage
import com.hinglishflow.android.data.ToneMode
import com.hinglishflow.android.engine.ProviderErrorCategory
import com.hinglishflow.android.engine.classifyHttpError
import com.hinglishflow.android.engine.cleanModelOutput
import com.hinglishflow.android.engine.redactSecrets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptsAndConfigTest {

    @Test
    fun deprecatedModelsMigrateAutomatically() {
        val cfg = AppConfig(
            geminiModel = "gemini-2.5-flash-lite",
            groqModel = "llama-3.3-70b-versatile",
            apiTimeoutSeconds = 5
        ).normalized()
        assertEquals("gemini-3.5-flash-lite", cfg.geminiModel)
        assertEquals("openai/gpt-oss-120b", cfg.groqModel)
        assertEquals(10, cfg.apiTimeoutSeconds)
    }

    @Test
    fun tonePromptsAreCompactAndIncludeExpectedMode() {
        val casual = Prompts.buildSystemPrompt(ToneMode.CASUAL)
        assertTrue(casual.contains("Selected Mode: Casual"))
        assertTrue(casual.length < 700) // Compact prompt saves ~65-70% tokens!
        assertTrue(Prompts.buildSystemPrompt(ToneMode.CHILL).contains("Selected Mode: Chill"))
        assertTrue(Prompts.buildSystemPrompt(ToneMode.FLIRTY).contains("Selected Mode: Flirty"))
        assertTrue(Prompts.buildSystemPrompt(ToneMode.FUNNY).contains("Selected Mode: Funny"))
        assertTrue(Prompts.buildSystemPrompt(ToneMode.POLITE).contains("Selected Mode: Polite"))
        assertTrue(Prompts.buildSystemPrompt(ToneMode.PROFESSIONAL).contains("Selected Mode: Pro"))
        assertTrue(Prompts.buildSystemPrompt(ToneMode.SHORT).contains("Selected Mode: Short"))
        assertTrue(Prompts.buildSystemPrompt(ToneMode.FIX).contains("Selected Mode: Fix"))
        assertEquals(ToneMode.PROFESSIONAL, ToneMode.fromKey("pro"))
    }

    @Test
    fun multiLanguagePromptsWork() {
        val zh = Prompts.buildSystemPrompt(ToneMode.CASUAL, TargetLanguage.CHINESE)
        assertTrue(zh.contains("Simplified Chinese"))

        val convertZh = Prompts.buildConvertPrompt(TargetLanguage.CHINESE, ToneMode.CASUAL)
        assertTrue(convertZh.contains("Simplified Chinese"))

        val readEn = Prompts.buildUnderstandPrompt(explainInHinglish = false)
        assertTrue(readEn.contains("English"))

        val readHinglish = Prompts.buildUnderstandPrompt(explainInHinglish = true)
        assertTrue(readHinglish.contains("Hinglish"))
    }

    @Test
    fun detectForeignScriptAccurately() {
        assertEquals("Chinese", Prompts.detectForeignScript("你好，最近怎么样？"))
        assertEquals("Japanese", Prompts.detectForeignScript("こんにちは、元気ですか？"))
        assertEquals("Korean", Prompts.detectForeignScript("안녕하세요"))
        assertEquals("Arabic", Prompts.detectForeignScript("مرحبا كيف حالك"))
        assertEquals("Russian", Prompts.detectForeignScript("Привет как дела"))
        assertEquals("Hindi", Prompts.detectForeignScript("क्या हाल है भाई"))
        assertNull(Prompts.detectForeignScript("bhai abhi busy hu"))
        assertNull(Prompts.detectForeignScript("hey bro how are u"))
    }

    @Test
    fun cleanModelOutputStripsOnlyAccidentalFences() {
        assertEquals("See you tomorrow.", cleanModelOutput("```\nSee you tomorrow.\n```", "kal milte h"))
        assertEquals("```\ncode\n```", cleanModelOutput("```\ncode\n```", "```\ncode\n```"))
        assertEquals("", cleanModelOutput("   ", "hi"))
    }

    @Test
    fun secretsAreRedacted() {
        val gemLeak = "Error with AIzaSyABCDEF1234567890abcdefg"
        val groqLeak = "Error with gsk_1234567890abcdefghijklmno"
        assertFalse(redactSecrets(gemLeak).contains("AIzaSyABCDEF"))
        assertFalse(redactSecrets(groqLeak).contains("gsk_1234567890"))
        assertTrue(redactSecrets(gemLeak).contains("[REDACTED]"))
    }

    @Test
    fun httpErrorsClassifyProperly() {
        assertEquals(ProviderErrorCategory.RATE_LIMIT, classifyHttpError(429, "Too many requests"))
        assertEquals(ProviderErrorCategory.QUOTA_EXHAUSTED, classifyHttpError(429, "Exceeded your current quota"))
        assertEquals(ProviderErrorCategory.AUTH_INVALID, classifyHttpError(401, "Invalid API key"))
        assertEquals(ProviderErrorCategory.MODEL_UNSUPPORTED, classifyHttpError(404, "model_not_found"))
        assertEquals(ProviderErrorCategory.SERVER_ERROR, classifyHttpError(503, "Service unavailable"))
    }
}
