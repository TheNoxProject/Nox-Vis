package com.noxproject.noxdiet.ai

import com.noxproject.noxdiet.data.prefs.ProviderType
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient

private fun empty(what: String): Nothing =
    throw AiException(AiErrorKind.BAD_RESPONSE, "The provider returned no text ($what).")

/** Google Gemini, via the generateContent REST endpoint. */
class GeminiProvider(
    private val apiKey: String,
    private val model: String,
    client: OkHttpClient,
    private val baseUrl: String = ProviderType.GEMINI.baseUrl
) : AiProvider {
    override val type = ProviderType.GEMINI
    override val supportsImages = true
    private val http = HttpTransport(client)

    override suspend fun complete(system: String, user: String, image: AiImage?, json: Boolean): String {
        val body = buildJsonObject {
            put("systemInstruction", buildJsonObject {
                put("parts", buildJsonArray { add(buildJsonObject { put("text", system) }) })
            })
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", user) })
                        if (image != null) {
                            add(buildJsonObject {
                                put("inlineData", buildJsonObject {
                                    put("mimeType", image.mimeType)
                                    put("data", image.base64)
                                })
                            })
                        }
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("temperature", 0.2)
                if (json) put("responseMimeType", "application/json")
            })
        }
        val url = "${baseUrl.trimEnd('/')}/v1beta/models/${model.removePrefix("models/")}:generateContent"
        val reply = http.postJson(url, mapOf("x-goog-api-key" to apiKey), body, apiKey)
        val parts = reply["candidates"].asArray()?.firstOrNull().asObject()
            ?.get("content").asObject()?.get("parts").asArray()
        val text = parts?.mapNotNull { it.asObject()?.get("text").asText() }?.joinToString("").orEmpty()
        if (text.isBlank()) empty("Gemini may have blocked the answer")
        return text
    }
}

/**
 * Any OpenAI-style chat completions endpoint: OpenAI itself, Groq, and the user's local server
 * (LM Studio, Ollama's OpenAI mode, llama.cpp and so on).
 */
class OpenAiCompatProvider(
    override val type: ProviderType,
    private val apiKey: String?,
    private val model: String,
    client: OkHttpClient,
    private val baseUrl: String,
    override val supportsImages: Boolean,
    private val jsonMode: Boolean
) : AiProvider {
    private val http = HttpTransport(client)

    override suspend fun complete(system: String, user: String, image: AiImage?, json: Boolean): String {
        val body = buildJsonObject {
            if (model.isNotBlank()) put("model", model)
            put("temperature", 0.2)
            if (jsonMode && json) put("response_format", buildJsonObject { put("type", "json_object") })
            put("messages", buildJsonArray {
                add(buildJsonObject { put("role", "system"); put("content", system) })
                add(buildJsonObject {
                    put("role", "user")
                    if (image == null) {
                        put("content", user)
                    } else {
                        put("content", buildJsonArray {
                            add(buildJsonObject { put("type", "text"); put("text", user) })
                            add(buildJsonObject {
                                put("type", "image_url")
                                put("image_url", buildJsonObject {
                                    put("url", "data:${image.mimeType};base64,${image.base64}")
                                })
                            })
                        })
                    }
                })
            })
        }
        val headers = if (apiKey.isNullOrBlank()) emptyMap() else mapOf("Authorization" to "Bearer $apiKey")
        val reply = http.postJson(chatUrl(baseUrl), headers, body, apiKey)
        val message = reply["choices"].asArray()?.firstOrNull().asObject()?.get("message").asObject()
        val text = message?.get("content").asText().orEmpty()
        if (text.isBlank()) empty(type.displayName)
        return text
    }

    companion object {
        /** Accepts "http://host:1234", "http://host:1234/v1" or a trailing slash. */
        fun chatUrl(base: String): String {
            val trimmed = base.trim().trimEnd('/')
            return if (trimmed.endsWith("/v1")) "$trimmed/chat/completions" else "$trimmed/v1/chat/completions"
        }
    }
}

/** Anthropic Claude, via the Messages API. */
class ClaudeProvider(
    private val apiKey: String,
    private val model: String,
    client: OkHttpClient,
    private val baseUrl: String = ProviderType.CLAUDE.baseUrl
) : AiProvider {
    override val type = ProviderType.CLAUDE
    override val supportsImages = true
    private val http = HttpTransport(client)

    override suspend fun complete(system: String, user: String, image: AiImage?, json: Boolean): String {
        val body: JsonObject = buildJsonObject {
            put("model", model)
            put("max_tokens", 1024)
            put("temperature", 0.2)
            put("system", system)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("content", buildJsonArray {
                        if (image != null) {
                            add(buildJsonObject {
                                put("type", "image")
                                put("source", buildJsonObject {
                                    put("type", "base64")
                                    put("media_type", image.mimeType)
                                    put("data", image.base64)
                                })
                            })
                        }
                        add(buildJsonObject { put("type", "text"); put("text", user) })
                    })
                })
            })
        }
        val headers = mapOf("x-api-key" to apiKey, "anthropic-version" to "2023-06-01")
        val reply = http.postJson("${baseUrl.trimEnd('/')}/v1/messages", headers, body, apiKey)
        val text = reply["content"].asArray()
            ?.mapNotNull { block -> block.asObject()?.takeIf { it["type"].asText() == "text" }?.get("text").asText() }
            ?.joinToString("").orEmpty()
        if (text.isBlank()) empty("Claude")
        return text
    }
}
