package com.noxproject.noxdiet.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (cont.isActive) cont.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            cont.resume(response)
        }
    })
}

/** Shared by every provider: one JSON POST with uniform error mapping and key redaction. */
internal class HttpTransport(private val client: OkHttpClient) {

    suspend fun postJson(url: String, headers: Map<String, String>, body: JsonObject, secret: String?): JsonObject {
        val request = try {
            Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }
                .post(body.toString().toRequestBody(JSON_TYPE)).build()
        } catch (e: IllegalArgumentException) {
            throw AiException(AiErrorKind.BAD_REQUEST, "The server address is not valid.")
        }

        val text = execute(request, secret)

        val parsed: JsonElement = try {
            Json.parseToJsonElement(text)
        } catch (e: Exception) {
            throw AiException(AiErrorKind.BAD_RESPONSE, "The server did not answer with JSON.")
        }
        return parsed as? JsonObject ?: throw AiException(AiErrorKind.BAD_RESPONSE, "Unexpected answer shape.")
    }

    /** One JSON GET, with the same error mapping. Used to list the models a key can use. */
    suspend fun getJson(url: String, headers: Map<String, String>, secret: String?): JsonObject {
        val request = try {
            Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.get().build()
        } catch (e: IllegalArgumentException) {
            throw AiException(AiErrorKind.BAD_REQUEST, "The server address is not valid.")
        }
        val text = execute(request, secret)
        val parsed: JsonElement = try {
            Json.parseToJsonElement(text)
        } catch (e: Exception) {
            throw AiException(AiErrorKind.BAD_RESPONSE, "The server did not answer with JSON.")
        }
        return parsed as? JsonObject ?: throw AiException(AiErrorKind.BAD_RESPONSE, "Unexpected answer shape.")
    }

    /** Sends the request and returns the body text, or throws a mapped [AiException]. */
    private suspend fun execute(request: Request, secret: String?, retry: Boolean = true): String {
        val code: Int
        val text: String
        try {
            val pair = withContext(Dispatchers.IO) {
                client.newCall(request).await().use { it.code to (it.body?.string().orEmpty()) }
            }
            code = pair.first
            text = pair.second
        } catch (e: IOException) {
            throw AiException(AiErrorKind.NETWORK, "Could not reach the server (${e.javaClass.simpleName}).", e)
        }
        if (code == 503 && retry) {
            // Overloaded models usually recover within seconds.
            kotlinx.coroutines.delay(2500)
            return execute(request, secret, retry = false)
        }
        if (code !in 200..299) throw errorFor(code, text, secret)
        return text
    }

    private fun errorFor(code: Int, body: String, secret: String?): AiException {
        val lowered = body.lowercase()
        val kind = when {
            code == 401 || code == 403 -> AiErrorKind.INVALID_KEY
            code == 400 && ("api key not valid" in lowered || "api_key_invalid" in lowered || "invalid api key" in lowered) ->
                AiErrorKind.INVALID_KEY
            code == 429 || code == 402 -> AiErrorKind.RATE_LIMIT // 402: out of credit, treated like out of quota
            code == 408 -> AiErrorKind.NETWORK
            code == 404 -> AiErrorKind.MODEL_NOT_FOUND
            code in 500..599 -> AiErrorKind.SERVER
            else -> AiErrorKind.BAD_REQUEST
        }
        var snippet = body.replace(Regex("\\s+"), " ").trim().take(160)
        if (!secret.isNullOrEmpty()) snippet = snippet.replace(secret, "***")
        return AiException(kind, "HTTP $code. $snippet".trim())
    }

    companion object {
        private val JSON_TYPE = "application/json".toMediaType()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(75, TimeUnit.SECONDS)
            .build()
    }
}

internal fun JsonElement?.asObject(): JsonObject? = this as? JsonObject
internal fun JsonElement?.asArray(): JsonArray? = this as? JsonArray
internal fun JsonElement?.asText(): String? = (this as? JsonPrimitive)?.contentOrNull
