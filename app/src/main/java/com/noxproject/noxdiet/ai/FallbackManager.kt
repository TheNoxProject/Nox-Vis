package com.noxproject.noxdiet.ai

import com.noxproject.noxdiet.data.prefs.ProviderType
import kotlinx.coroutines.CancellationException

/** What went wrong with one provider, kept for the Settings "last error" line. */
data class AiAttempt(val provider: ProviderType, val kind: AiErrorKind, val message: String)

enum class FailureReason {
    /** No provider is configured: no key saved, or every key was marked invalid. */
    NO_PROVIDER,
    /** At least one provider failed in a way that may pass later (offline, busy). Worth queueing. */
    TEMPORARY,
    /** Every provider refused or answered nonsense. Ask the user for manual entry. */
    REJECTED
}

sealed interface AiOutcome<out T> {
    data class Success<T>(val value: T, val provider: ProviderType, val attempts: List<AiAttempt>) : AiOutcome<T>
    data class Failure(val reason: FailureReason, val attempts: List<AiAttempt>) : AiOutcome<Nothing>
}

/**
 * Walks the user's provider order until one gives a usable answer.
 *
 * - An unusable answer (bad JSON) is retried once on the same provider with a nudge.
 * - Rate limits, outages and network errors move straight on to the next provider.
 * - An invalid key is reported through [onInvalidKey] so it is skipped from then on.
 */
class FallbackManager(
    private val providers: suspend (needsImage: Boolean) -> List<AiProvider>,
    private val onInvalidKey: (ProviderType) -> Unit = {},
    /** Called after each provider try: null kind means it worked. Feeds the status line in Settings. */
    private val onResult: (ProviderType, AiErrorKind?) -> Unit = { _, _ -> }
) {
    suspend fun <T> run(
        system: String,
        user: String,
        image: AiImage? = null,
        json: Boolean = true,
        parse: (String) -> T
    ): AiOutcome<T> {
        val chain = providers(image != null)
        if (chain.isEmpty()) return AiOutcome.Failure(FailureReason.NO_PROVIDER, emptyList())

        val attempts = mutableListOf<AiAttempt>()
        for (provider in chain) {
            var prompt = user
            for (try_ in 1..2) {
                try {
                    val raw = provider.complete(system, prompt, image, json)
                    val value = try {
                        parse(raw)
                    } catch (e: AiException) {
                        throw e
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        throw AiException(AiErrorKind.BAD_RESPONSE, "The answer could not be read.", e)
                    }
                    onResult(provider.type, null)
                    return AiOutcome.Success(value, provider.type, attempts)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: AiException) {
                    attempts += AiAttempt(provider.type, e.kind, e.message.orEmpty())
                    if (e.kind == AiErrorKind.INVALID_KEY) onInvalidKey(provider.type)
                    if (e.kind != AiErrorKind.BAD_RESPONSE) onResult(provider.type, e.kind)
                    if (e.kind == AiErrorKind.BAD_RESPONSE && try_ == 1) {
                        prompt = user + AiPrompts.REPAIR_SUFFIX
                        continue
                    }
                    break
                }
            }
        }
        val reason = if (attempts.any { it.kind.isTemporary }) FailureReason.TEMPORARY else FailureReason.REJECTED
        return AiOutcome.Failure(reason, attempts)
    }
}
