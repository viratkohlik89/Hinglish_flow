package com.hinglishflow.android.engine

import com.hinglishflow.android.data.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.Locale
import java.util.concurrent.TimeUnit

class GeminiProvider(
    private val baseHttpClient: OkHttpClient,
    private val apiKey: String,
    override val modelName: String = AppConfig.DEFAULT_GEMINI_MODEL
) : TranslationProvider {

    override val name: String = "Gemini"
    override val isConfigured: Boolean
        get() = apiKey.isNotBlank()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun clientFor(timeoutSeconds: Int): OkHttpClient {
        // Google Gemini API enforces a minimum 10s deadline.
        val safeSec = timeoutSeconds.coerceAtLeast(10).toLong()
        return baseHttpClient.newBuilder()
            .connectTimeout(safeSec, TimeUnit.SECONDS)
            .readTimeout(safeSec, TimeUnit.SECONDS)
            .writeTimeout(safeSec, TimeUnit.SECONDS)
            .callTimeout(safeSec, TimeUnit.SECONDS)
            .build()
    }

    private fun buildGenerationConfig(
        temperature: Double = 0.2,
        maxOutputTokens: Int? = null
    ): JSONObject {
        val gen = JSONObject().put("temperature", temperature)
        if (maxOutputTokens != null) {
            gen.put("maxOutputTokens", maxOutputTokens)
        }
        val modelLow = modelName.lowercase(Locale.ROOT)
        if (modelLow.contains("2.5-flash")) {
            gen.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
        } else if ((modelLow.contains("gemini-3") || modelLow.contains("gemini-4")) &&
            (modelLow.contains("flash") || modelLow.contains("lite"))
        ) {
            gen.put("thinkingConfig", JSONObject().put("thinkingLevel", "MINIMAL"))
        }
        return gen
    }

    override suspend fun translate(
        text: String,
        systemPrompt: String,
        timeoutSeconds: Int,
        temperature: Double,
        maxOutputTokens: Int?
    ): String =
        withContext(Dispatchers.IO) {
            if (!isConfigured) {
                throw ProviderException(name, ProviderErrorCategory.AUTH_INVALID, "Gemini API key not configured")
            }

            val cap = maxOutputTokens ?: estimateMaxOutputTokens(text, modelName)
            val payload = JSONObject()
                .put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
                )
                .put(
                    "contents",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", JSONArray().put(JSONObject().put("text", text)))
                    )
                )
                .put("generationConfig", buildGenerationConfig(temperature = temperature, maxOutputTokens = cap))

            val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent"
            val request = Request.Builder()
                .url(url)
                .addHeader("x-goog-api-key", apiKey)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            try {
                clientFor(timeoutSeconds).newCall(request).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val message = extractErrorMessage(rawBody, "HTTP ${response.code}")
                        throw ProviderException(
                            provider = name,
                            category = classifyHttpError(response.code, message),
                            message = message,
                            retryAfterSeconds = parseRetryAfterSeconds(response.header("Retry-After")),
                            statusCode = response.code
                        )
                    }

                    val extracted = extractCandidateText(rawBody)
                    val cleaned = cleanModelOutput(extracted, text)
                    if (cleaned.isEmpty()) {
                        throw ProviderException(name, ProviderErrorCategory.EMPTY_RESPONSE, "Empty response from Gemini")
                    }
                    cleaned
                }
            } catch (e: ProviderException) {
                throw e
            } catch (_: SocketTimeoutException) {
                throw ProviderException(name, ProviderErrorCategory.TIMEOUT, "Request timed out")
            } catch (e: IOException) {
                throw ProviderException(name, ProviderErrorCategory.NETWORK, e.message ?: "Network error")
            }
        }

    override suspend fun testConnection(timeoutSeconds: Int): ProviderStatus = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext ProviderStatus(false, "API key not configured")
        val payload = JSONObject()
            .put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "Reply with OK.")))
            )
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", "OK")))
                )
            )
            .put("generationConfig", buildGenerationConfig(temperature = 0.0, maxOutputTokens = 32))

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent"
        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        try {
            clientFor(timeoutSeconds).newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val msg = extractErrorMessage(rawBody, "HTTP ${response.code}")
                    val cat = classifyHttpError(response.code, msg)
                    return@withContext ProviderStatus(false, "${cat.key}: ${redactSecrets(msg)}")
                }
                val txt = extractCandidateText(rawBody)
                if (!txt.isNullOrBlank()) {
                    ProviderStatus(true, "Connected ($modelName)")
                } else {
                    ProviderStatus(false, "Empty test response from Gemini")
                }
            }
        } catch (_: SocketTimeoutException) {
            ProviderStatus(false, "timeout: Request timed out")
        } catch (e: IOException) {
            ProviderStatus(false, "network: ${redactSecrets(e.message ?: "Connection failed")}")
        }
    }

    override suspend fun listModels(timeoutSeconds: Int): List<String> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext emptyList()
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models")
            .addHeader("x-goog-api-key", apiKey)
            .get()
            .build()

        try {
            clientFor(timeoutSeconds).newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val json = JSONObject(response.body?.string().orEmpty())
                val arr = json.optJSONArray("models") ?: return@withContext emptyList()
                val result = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val short = obj.optString("name").removePrefix("models/")
                    if (!short.startsWith("gemini-")) continue
                    if (listOf("embedding", "imagen", "veo", "aqa", "tts", "robotics").any { short.contains(it) }) {
                        continue
                    }
                    val methods = obj.optJSONArray("supportedGenerationMethods")
                    var supportsGen = methods == null
                    if (methods != null) {
                        for (j in 0 until methods.length()) {
                            if (methods.optString(j) == "generateContent") {
                                supportsGen = true
                                break
                            }
                        }
                    }
                    if (supportsGen && short !in result) {
                        result.add(short)
                    }
                }
                result
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun extractCandidateText(rawJson: String): String? {
        return try {
            val root = JSONObject(rawJson)
            val candidates = root.optJSONArray("candidates") ?: return null
            if (candidates.length() == 0) return null
            val parts = candidates.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts") ?: return null
            val builder = StringBuilder()
            for (i in 0 until parts.length()) {
                val p = parts.optJSONObject(i) ?: continue
                if (p.optBoolean("thought", false)) continue
                val t = p.optString("text", "")
                if (t.isNotEmpty()) builder.append(t)
            }
            builder.toString().ifBlank { null }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractErrorMessage(rawJson: String, fallback: String): String {
        return try {
            val root = JSONObject(rawJson)
            root.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() } ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }
}
