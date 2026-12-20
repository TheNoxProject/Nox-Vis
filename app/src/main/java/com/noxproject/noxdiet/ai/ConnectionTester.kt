package com.noxproject.noxdiet.ai

sealed interface TestResult {
    data object Ok : TestResult
    data class Failed(val kind: AiErrorKind, val message: String) : TestResult
}

/** Backs the "Test connection" button in Settings. Costs a few tokens. */
object ConnectionTester {
    suspend fun test(provider: AiProvider): TestResult = try {
        val reply = provider.complete(
            system = "You are a connection test. Reply with exactly this JSON and nothing else: {\"ok\":true}",
            user = "ping"
        )
        if (reply.isBlank()) TestResult.Failed(AiErrorKind.BAD_RESPONSE, "Empty reply.") else TestResult.Ok
    } catch (e: AiException) {
        TestResult.Failed(e.kind, e.message.orEmpty())
    }

    /** One short line for the user. */
    fun describe(result: TestResult.Failed): String = when (result.kind) {
        AiErrorKind.INVALID_KEY -> "The key was rejected. Check that you copied all of it."
        AiErrorKind.RATE_LIMIT -> "The key works but is out of quota or rate limited right now."
        AiErrorKind.NETWORK -> "Could not connect. Check your internet or the server address." +
            result.message.substringAfter("(", "").substringBefore(")", "").let { if (it.isNotBlank()) " ($it)" else "" }
        AiErrorKind.SERVER -> "The provider is having problems. Try again later. ${result.message}"
        AiErrorKind.MODEL_NOT_FOUND -> "That model name was not found. Check it in Settings."
        AiErrorKind.BAD_REQUEST -> "The provider refused the request. ${result.message}"
        AiErrorKind.BAD_RESPONSE -> "The provider answered, but not in a usable way."
    }
}
