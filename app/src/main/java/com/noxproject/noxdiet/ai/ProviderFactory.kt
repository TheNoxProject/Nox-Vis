package com.noxproject.noxdiet.ai

import com.noxproject.noxdiet.data.prefs.AppSettings
import com.noxproject.noxdiet.data.prefs.PreferencesManager
import com.noxproject.noxdiet.data.prefs.ProviderType
import com.noxproject.noxdiet.data.prefs.SecureKeyStore
import okhttp3.OkHttpClient

/** Builds the usable providers, in the user's order, from saved keys and settings. */
class ProviderFactory(
    private val keys: SecureKeyStore,
    private val prefs: PreferencesManager,
    private val client: OkHttpClient = HttpTransport.defaultClient()
) {
    suspend fun build(needsImage: Boolean): List<AiProvider> {
        val settings = prefs.current()
        return settings.fallbackOrder.distinct()
            .mapNotNull { create(it, settings) }
            .filter { !needsImage || it.supportsImages }
    }

    private fun create(type: ProviderType, settings: AppSettings): AiProvider? {
        val model = settings.models[type]?.takeIf { it.isNotBlank() } ?: type.defaultModel
        if (type != ProviderType.LOCAL && keys.isMarkedInvalid(type)) return null
        val key = keys.getKey(type)
        val plain = createWith(type, key, model, settings.localUrl) ?: return null
        return SelfHealingProvider(
            type = type, supportsImages = plain.supportsImages, key = key, localUrl = settings.localUrl,
            model = model, client = client,
            build = { m -> createWith(type, key, m, settings.localUrl)!! },
            onModelChosen = { prefs.setModel(type, it) }
        )
    }

    /** Builds one provider from explicit values, for the Settings "Test connection" button. */
    fun createWith(type: ProviderType, key: String?, model: String, localUrl: String): AiProvider? {
        val usedModel = model.takeIf { it.isNotBlank() } ?: type.defaultModel
        if (type == ProviderType.LOCAL) {
            val url = localUrl.trim()
            if (url.isEmpty()) return null
            return OpenAiCompatProvider(
                type = type, apiKey = key?.takeIf { it.isNotBlank() }, model = usedModel, client = client,
                baseUrl = url, supportsImages = false, jsonMode = false
            )
        }
        val k = key?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when (type) {
            ProviderType.GEMINI -> GeminiProvider(k, usedModel, client)
            ProviderType.CLAUDE -> ClaudeProvider(k, usedModel, client)
            ProviderType.OPENAI -> OpenAiCompatProvider(
                type, k, usedModel, client, type.baseUrl, supportsImages = true, jsonMode = true
            )
            ProviderType.GROQ -> OpenAiCompatProvider(
                type, k, usedModel, client, type.baseUrl, supportsImages = false, jsonMode = true
            )
            ProviderType.MISTRAL -> OpenAiCompatProvider(
                type, k, usedModel, client, type.baseUrl, supportsImages = true, jsonMode = true
            )
            // Free and routed models differ in what they accept, so no JSON mode and no photos here.
            ProviderType.OPENROUTER -> OpenAiCompatProvider(
                type, k, usedModel, client, type.baseUrl, supportsImages = false, jsonMode = false
            )
            ProviderType.LOCAL -> null
        }
    }
}
