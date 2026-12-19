package com.noxproject.noxdiet.ai

import com.noxproject.noxdiet.data.prefs.ProviderType
import kotlinx.serialization.Serializable

/** One food as estimated by an AI provider, for exactly one portion (see AiPrompts). */
@Serializable
data class ParsedFood(
    val name: String,
    val portion: String,
    val calories: Int,
    val protein: Float,
    val carbs: Float,
    val fat: Float,
    val fiber: Float,
    val iron: Float = 0f,
    val calcium: Float = 0f,
    val sodium: Float = 0f,
    val sugar: Float = 0f,
    val vitB12: Float = 0f,
    val vitD: Float = 0f,
    val confidence: String = "medium"
)

/** The JSON stored in the food cache: the per-portion estimate for one phrase. */
@Serializable
data class AiFoodResponse(val items: List<ParsedFood>)

/** A picture sent to a vision-capable provider. */
class AiImage(val mimeType: String, val base64: String)

enum class AiErrorKind {
    /** 401/403, or the provider said the key is not valid. The key gets marked invalid. */
    INVALID_KEY,
    RATE_LIMIT,
    NETWORK,
    SERVER,
    MODEL_NOT_FOUND,
    BAD_REQUEST,
    /** The provider answered, but not with usable JSON. */
    BAD_RESPONSE;

    /** Worth trying again later, so a phrase can wait in the offline queue. */
    val isTemporary: Boolean get() = this == NETWORK || this == RATE_LIMIT || this == SERVER
}

class AiException(val kind: AiErrorKind, message: String, cause: Throwable? = null) :
    Exception(message, cause)

/** One AI service. Implementations never log or include the API key in messages. */
interface AiProvider {
    val type: ProviderType
    val supportsImages: Boolean

    /**
     * Sends one request and returns the raw text of the answer. Throws [AiException].
     * [json] asks the provider for a JSON-only answer; pass false for free text.
     */
    suspend fun complete(system: String, user: String, image: AiImage? = null, json: Boolean = true): String
}
