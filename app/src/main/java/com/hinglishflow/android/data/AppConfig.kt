package com.hinglishflow.android.data

enum class ToneMode(
    val key: String,
    val label: String,
    val shortHint: String,
    val temperature: Double
) {
    CASUAL("casual", "Casual", "Human chat · exact meaning · no commas", 0.15),
    CHILL("chill", "Chill", "Warm & relaxed · keeps meaning", 0.25),
    FLIRTY("flirty", "Flirty", "Smooth & playful · stays on topic", 0.40),
    FUNNY("funny", "Funny", "Light witty twist · keeps meaning", 0.45),
    POLITE("polite", "Polite", "Warm & respectful", 0.15),
    PROFESSIONAL("professional", "Pro", "Sharp & workplace-ready", 0.10),
    SHORT("short", "Short", "Crisp one-liner · zero fluff", 0.10),
    FIX("fix", "Fix", "Clean broken English & typos", 0.10);

    companion object {
        fun fromKey(value: String?, default: ToneMode = CASUAL): ToneMode {
            val normalized = value?.trim()?.lowercase() ?: return default
            if (normalized == "pro") return PROFESSIONAL
            return entries.firstOrNull { it.key == normalized } ?: default
        }
    }
}

enum class TargetLanguage(
    val key: String,
    val label: String,
    val shortCode: String,
    val promptName: String
) {
    ENGLISH("en", "English", "EN", "English"),
    CHINESE("zh", "中文", "中文", "Simplified Chinese"),
    HINDI("hi", "हिंदी", "HI", "Hindi (Devanagari)"),
    JAPANESE("ja", "日本語", "JA", "Japanese"),
    KOREAN("ko", "한국어", "KO", "Korean"),
    SPANISH("es", "Español", "ES", "Spanish"),
    FRENCH("fr", "Français", "FR", "French"),
    GERMAN("de", "Deutsch", "DE", "German"),
    ARABIC("ar", "العربية", "AR", "Arabic"),
    RUSSIAN("ru", "Русский", "RU", "Russian");

    companion object {
        fun fromKey(value: String?, default: TargetLanguage = ENGLISH): TargetLanguage {
            val normalized = value?.trim()?.lowercase() ?: return default
            return entries.firstOrNull { it.key == normalized } ?: default
        }
    }
}

enum class PreferredProvider(val key: String, val label: String) {
    GEMINI("gemini", "Gemini"),
    GROQ("groq", "Groq");

    companion object {
        fun fromKey(value: String?, default: PreferredProvider = GEMINI): PreferredProvider {
            val normalized = value?.trim()?.lowercase() ?: return default
            return entries.firstOrNull { it.key == normalized } ?: default
        }
    }
}

enum class ThemeMode(val key: String, val label: String) {
    SYSTEM("system", "System"),
    DARK("dark", "Dark"),
    LIGHT("light", "Light");

    companion object {
        fun fromKey(value: String?, default: ThemeMode = SYSTEM): ThemeMode {
            val normalized = value?.trim()?.lowercase() ?: return default
            return entries.firstOrNull { it.key == normalized } ?: default
        }
    }
}

data class AppConfig(
    val geminiApiKey: String = "",
    val groqApiKey: String = "",
    val geminiModel: String = DEFAULT_GEMINI_MODEL,
    val groqModel: String = DEFAULT_GROQ_MODEL,
    val defaultTone: ToneMode = ToneMode.CASUAL,
    val targetLanguage: TargetLanguage = TargetLanguage.ENGLISH,
    val preferredProvider: PreferredProvider = PreferredProvider.GEMINI,
    val cacheEnabled: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val geminiCooldownSeconds: Int = DEFAULT_COOLDOWN_SECONDS,
    val apiTimeoutSeconds: Int = DEFAULT_API_TIMEOUT_SECONDS,
    val maxInputLength: Int = DEFAULT_MAX_INPUT_LENGTH,
    val autoCopyResult: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val floatingBubbleEnabled: Boolean = false
) {
    val hasAnyApiKey: Boolean
        get() = geminiApiKey.isNotBlank() || groqApiKey.isNotBlank()

    fun normalized(): AppConfig {
        val rawGem = geminiModel.trim().ifEmpty { DEFAULT_GEMINI_MODEL }
        val migratedGem = DEPRECATED_GEMINI_MODELS[rawGem] ?: rawGem

        val rawGroq = groqModel.trim().ifEmpty { DEFAULT_GROQ_MODEL }
        val migratedGroq = DEPRECATED_GROQ_MODELS[rawGroq] ?: rawGroq

        return copy(
            geminiApiKey = geminiApiKey.trim(),
            groqApiKey = groqApiKey.trim(),
            geminiModel = migratedGem,
            groqModel = migratedGroq,
            geminiCooldownSeconds = geminiCooldownSeconds.coerceIn(5, 86400),
            apiTimeoutSeconds = apiTimeoutSeconds.coerceIn(10, 60),
            maxInputLength = maxInputLength.coerceIn(50, 100000)
        )
    }

    companion object {
        const val DEFAULT_GEMINI_MODEL = "gemini-3.5-flash-lite"
        const val DEFAULT_GROQ_MODEL = "openai/gpt-oss-120b"
        const val DEFAULT_COOLDOWN_SECONDS = 600
        const val DEFAULT_API_TIMEOUT_SECONDS = 10
        const val DEFAULT_MAX_INPUT_LENGTH = 12000

        val GEMINI_MODEL_PRESETS = listOf(
            "gemini-3.5-flash-lite",
            "gemini-3.5-flash",
            "gemini-3.8-flash"
        )

        val GROQ_MODEL_PRESETS = listOf(
            "openai/gpt-oss-120b",
            "openai/gpt-oss-20b",
            "qwen/qwen3.8-27b"
        )

        val DEPRECATED_GEMINI_MODELS = mapOf(
            "gemini-2.5-flash-lite" to DEFAULT_GEMINI_MODEL
        )

        val DEPRECATED_GROQ_MODELS = mapOf(
            "llama-3.3-70b-versatile" to DEFAULT_GROQ_MODEL,
            "llama-3.1-8b-instant" to "openai/gpt-oss-20b"
        )
    }
}
