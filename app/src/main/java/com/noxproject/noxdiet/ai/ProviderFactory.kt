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
        if (type == ProviderType.LOCAL) {
            val url = settings.localUrl.trim()
            if (url.isEmpty()) return null
            return OpenAiCompatProvider(
                type = type, apiKey = keys.getKey(type), model = model, client = client,
                baseUrl = url, supportsImages = false, jsonMode = false
            )
        }
        val key = keys.getKey(type) ?: return null
        if (keys.isMarkedInvalid(type)) return null
        return when (type) {
            ProviderType.GEMINI -> GeminiProvider(key, model, client)
            ProviderType.CLAUDE -> ClaudeProvider(key, model, client)
            ProviderType.OPENAI -> OpenAiCompatProvider(
                type, key, model, client, type.baseUrl, supportsImages = true, jsonMode = true
            )
            ProviderType.GROQ -> OpenAiCompatProvider(
                type, key, model, client, type.baseUrl, supportsImages = false, jsonMode = true
            )
            ProviderType.LOCAL -> null
        }
    }
}
