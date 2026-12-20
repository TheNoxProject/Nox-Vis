package com.noxproject.noxdiet.ai

import com.noxproject.noxdiet.data.prefs.ProviderType
import okhttp3.OkHttpClient

/**
 * Wraps a provider so a retired or renamed model never needs the user's attention. When the
 * provider says the model does not exist, it asks which models the key can use, tries the best
 * few, keeps the first one that works and remembers it.
 */
class SelfHealingProvider(
    override val type: ProviderType,
    override val supportsImages: Boolean,
    private val key: String?,
    private val localUrl: String,
    private var model: String,
    private val client: OkHttpClient,
    private val build: (model: String) -> AiProvider,
    private val onModelChosen: suspend (String) -> Unit
) : AiProvider {

    override suspend fun complete(system: String, user: String, image: AiImage?, json: Boolean): String {
        try {
            return build(model).complete(system, user, image, json)
        } catch (e: AiException) {
            // A model that is gone, over its own quota, or that never answers (a timeout shows up as a
            // network error) is worth swapping. heal() first checks the key can list models, so a
            // phone that is really offline still fails fast with the original error.
            if (e.kind !in SWAPPABLE) throw e
            return heal(e, system, user, image, json)
        }
    }

    private suspend fun heal(original: AiException, system: String, user: String, image: AiImage?, json: Boolean): String {
        val ids = try {
            ModelCatalog.list(type, key, localUrl, client)
        } catch (e: AiException) {
            throw original
        }
        var last: AiException = original
        for (candidate in ModelCatalog.rank(type, ids).filter { it != model }.take(MAX_TRIES)) {
            try {
                val text = build(candidate).complete(system, user, image, json)
                model = candidate
                onModelChosen(candidate)
                return text
            } catch (e: AiException) {
                last = e
                // Wrong model, no quota on this model, or a model that cannot take this input: try the next.
                if (e.kind !in SWAPPABLE && e.kind != AiErrorKind.BAD_REQUEST) throw e
            }
        }
        throw last
    }

    private companion object {
        const val MAX_TRIES = 4
        val SWAPPABLE = setOf(AiErrorKind.MODEL_NOT_FOUND, AiErrorKind.RATE_LIMIT, AiErrorKind.NETWORK, AiErrorKind.SERVER)
    }
}
