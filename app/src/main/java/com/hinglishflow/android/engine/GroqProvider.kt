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

class GroqProvider(
    private val baseHttpClient: OkHttpClient,
    private val apiKey: String,
    override val modelName: String = AppConfig.DEFAULT_GROQ_MODEL
) : TranslationProvider {

    override val name: String = "Groq"
    override val isConfigured: Boolean
        get() = apiKey.isNotBlank()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun clientFor(timeoutSeconds: Int): OkHttpClient {
        val safeSec = timeoutSeconds.coerceIn(5, 60).toLong()
        return baseHttpClient.newBuilder()
            .connectTimeout(safeSec, TimeUnit.SECONDS)
            .readTimeout(safeSec, TimeUnit.SECONDS)
            .writeTimeout(safeSec, TimeUnit.SECONDS)
            .callTimeout(safeSec, TimeUnit.SECONDS)
            .build()
    }

    private fun basePayload(
        systemPrompt: String,
        userText: String,
        temperature: Double = 0.2,
        maxTokens: Int? = null
    ): JSONObject {
        val obj = JSONObject()
            .put("model", modelName)
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemPrompt))
                    .put(JSONObject().put("role", "user").put("content", userText))
            )
            .put("temperature", temperature)

        if (maxTokens != null) {
            obj.put("max_completion_tokens", maxTokens)
        }
        if (modelName.lowercase(Locale.ROOT).contains("gpt-oss")) {
            obj.put("reasoning_effort", "low")
            obj.put("include_reasoning", false)
        }
        return obj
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
                throw ProviderException(name, ProviderErrorCategory.AUTH_INVALID, "Groq API key not configured")
            }

            val cap = maxOutputTokens ?: estimateMaxOutputTokens(text, modelName)
            val payload = basePayload(systemPrompt, text, temperature = temperature, maxTokens = cap)
            val request = Request.Builder()
                .url("https://api.groq.com/openai/v1/chat/completions")
                .addHeader("Authorization", "Bearer $apiKey")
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

                    val content = extractContent(rawBody)
                    val cleaned = cleanModelOutput(content, text)
                    if (cleaned.isEmpty()) {
                        throw ProviderException(name, ProviderErrorCategory.EMPTY_RESPONSE, "Empty response from Groq")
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
        val payload = basePayload("Reply with OK.", "OK", temperature = 0.0, maxTokens = 64)
        val request = Request.Builder()
            .url("https://api.groq.com/openai/v1/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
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
                val content = extractContent(rawBody)
                if (!content.isNullOrBlank()) {
                    ProviderStatus(true, "Connected ($modelName)")
                } else {
                    ProviderStatus(false, "Empty test response from Groq")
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
            .url("https://api.groq.com/openai/v1/models")
            .addHeader("Authorization", "Bearer $apiKey")
            .get()
            .build()

        try {
            clientFor(timeoutSeconds).newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val json = JSONObject(response.body?.string().orEmpty())
                val data = json.optJSONArray("data") ?: return@withContext emptyList()
                val result = mutableListOf<String>()
                for (i in 0 until data.length()) {
                    val id = data.optJSONObject(i)?.optString("id").orEmpty()
                    if (id.isEmpty()) continue
                    val low = id.lowercase(Locale.ROOT)
                    if (listOf("whisper", "guard", "safeguard", "tts", "playai").any { low.contains(it) }) {
                        continue
                    }
                    if (id !in result) result.add(id)
                }
                result.sorted()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun extractContent(rawJson: String): String? {
        return try {
            val root = JSONObject(rawJson)
            root.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.takeIf { it.isNotBlank() }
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
