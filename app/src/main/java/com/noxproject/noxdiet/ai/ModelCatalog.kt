package com.noxproject.noxdiet.ai

import com.noxproject.noxdiet.data.prefs.ProviderType
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient

/**
 * Asks a provider which models a key can actually use, and picks a sensible one.
 * Providers retire models over time, so a built-in default can stop working; this keeps the app
 * from depending on one fixed name.
 */
object ModelCatalog {

    /** The usable chat model names for this key, or throws an [AiException] (bad key, no network and so on). */
    suspend fun list(type: ProviderType, key: String?, localUrl: String, client: OkHttpClient): List<String> {
        val http = HttpTransport(client)
        return when (type) {
            ProviderType.GEMINI -> parseGemini(
                http.getJson("${type.baseUrl}v1beta/models?pageSize=1000", mapOf("x-goog-api-key" to key.orEmpty()), key)
            )
            ProviderType.CLAUDE -> parseData(
                http.getJson("${type.baseUrl}v1/models?limit=100", mapOf("x-api-key" to key.orEmpty(), "anthropic-version" to "2023-06-01"), key), type
            )
            ProviderType.OPENAI, ProviderType.GROQ, ProviderType.MISTRAL, ProviderType.OPENROUTER -> parseData(
                http.getJson(modelsUrl(type.baseUrl), mapOf("Authorization" to "Bearer ${key.orEmpty()}"), key), type
            )
            ProviderType.LOCAL -> parseData(
                http.getJson(modelsUrl(localUrl), if (key.isNullOrBlank()) emptyMap() else mapOf("Authorization" to "Bearer $key"), key), type
            )
        }
    }

    /** "http://host:1234", "http://host:1234/v1" and trailing slashes all work. */
    fun modelsUrl(base: String): String {
        val trimmed = base.trim().trimEnd('/')
        return if (trimmed.endsWith("/v1")) "$trimmed/models" else "$trimmed/v1/models"
    }

    private val geminiSkip = Regex("embedding|tts|image|live|audio|robotics|computer-use|learnlm|aqa|imagen|veo", RegexOption.IGNORE_CASE)
    private val openAiSkip = Regex("embedding|audio|realtime|transcribe|tts|image|search|moderation|instruct|codex|whisper|dall-e|davinci|babbage", RegexOption.IGNORE_CASE)
    private val mistralSkip = Regex("embed|moderation|ocr|transcribe|voxtral|codestral-mamba|mamba", RegexOption.IGNORE_CASE)
    private val routerSkip = Regex("embed|moderation|whisper|tts|audio|image|vision-preview|-online|:extended", RegexOption.IGNORE_CASE)
    private val groqSkip = Regex("whisper|guard|tts|playai|orpheus|safeguard|embed", RegexOption.IGNORE_CASE)

    internal fun parseGemini(root: JsonObject): List<String> =
        (root["models"].asArray() ?: emptyList()).mapNotNull { m ->
            val o = m.asObject() ?: return@mapNotNull null
            val name = o["name"].asText()?.removePrefix("models/") ?: return@mapNotNull null
            val methods = o["supportedGenerationMethods"].asArray()?.mapNotNull { it.asText() }.orEmpty()
            name.takeIf { "generateContent" in methods && it.startsWith("gemini-") && !geminiSkip.containsMatchIn(it) }
        }.distinct()

    internal fun parseData(root: JsonObject, type: ProviderType): List<String> =
        (root["data"].asArray() ?: emptyList()).mapNotNull { m ->
            val id = m.asObject()?.get("id").asText() ?: return@mapNotNull null
            when (type) {
                ProviderType.OPENAI -> id.takeIf { Regex("^(gpt-|o\\d|chatgpt-)").containsMatchIn(it) && !openAiSkip.containsMatchIn(it) }
                ProviderType.GROQ -> id.takeIf { !groqSkip.containsMatchIn(it) }
                ProviderType.MISTRAL -> id.takeIf { !mistralSkip.containsMatchIn(it) }
                ProviderType.OPENROUTER -> id.takeIf { !routerSkip.containsMatchIn(it) }
                else -> id
            }
        }.distinct()

    /** The best default among [ids]: a fast, cheap, current model. Null when the list is empty. */
    fun pick(type: ProviderType, ids: List<String>): String? {
        if (ids.isEmpty()) return null
        fun newest(regex: Regex): String? =
            ids.mapNotNull { id -> regex.matchEntire(id)?.let { id to it.groupValues[1].toDouble() } }
                .maxByOrNull { it.second }?.first
        return when (type) {
            ProviderType.GEMINI ->
                newest(Regex("^gemini-(\\d+(?:\\.\\d+)?)-flash$"))
                    ?: ids.firstOrNull { "flash" in it && "lite" !in it }
                    ?: ids.firstOrNull { "flash" in it }
            ProviderType.OPENAI ->
                newest(Regex("^gpt-(\\d+(?:\\.\\d+)?)o?-mini$"))
                    ?: ids.firstOrNull { "mini" in it }
            ProviderType.CLAUDE ->
                ids.filter { "haiku" in it }.maxOrNull() ?: ids.filter { "sonnet" in it }.maxOrNull()
            ProviderType.GROQ ->
                ids.firstOrNull { "llama" in it && "versatile" in it }
                    ?: ids.firstOrNull { "gpt-oss" in it }
                    ?: ids.firstOrNull { "llama" in it }
            ProviderType.MISTRAL ->
                ids.firstOrNull { it == "mistral-small-latest" }
                    ?: ids.filter { "small" in it && "latest" in it }.firstOrNull()
                    ?: ids.firstOrNull { "small" in it }
            // Free models first, so a key with no credit still works as a backup.
            ProviderType.OPENROUTER ->
                ids.firstOrNull { it == "openrouter/auto" }
                    ?: ids.firstOrNull { it.endsWith(":free") }
            ProviderType.LOCAL -> null
        } ?: ids.first()
    }

    /**
     * Every usable model, best first. The first few are tried in turn, so an unfamiliar model name
     * or a model with no free quota never leaves the user stuck. Fast, cheap "flash" and "mini"
     * style models come first, then the rest by name, newest-looking first.
     */
    fun rank(type: ProviderType, ids: List<String>): List<String> {
        val best = pick(type, ids)
        // Whole words only: "gemini" contains "mini", which must not count as a mini model.
        fun tier(id: String): Int {
            val words = id.lowercase().split(Regex("[^a-z0-9]+")).toSet()
            return when {
                id == best -> 0
                type == ProviderType.OPENROUTER && id.endsWith(":free") -> 1
                "flash" in words && "lite" !in words -> 1
                words.any { it in setOf("mini", "haiku", "instant", "versatile", "flash") } -> 2
                words.any { it in setOf("pro", "opus", "ultra") } -> 4
                else -> 3
            }
        }
        return ids.distinct().sortedWith(compareBy<String> { tier(it) }.thenByDescending { it })
    }

    /** True when [model] (typed by the user, maybe with a "models/" prefix) is in [ids]. */
    fun contains(ids: List<String>, model: String): Boolean = model.removePrefix("models/") in ids
}
