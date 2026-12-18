package com.noxproject.noxdiet.ai

import com.noxproject.noxdiet.data.prefs.ProviderType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FallbackManagerTest {
    private val goodJson = """{"items":[{"name":"Roti","portion":"1 roti","calories":100,"protein":3,"carbs":20,"fat":1,"fiber":2}]}"""

    private class Fake(
        override val type: ProviderType,
        override val supportsImages: Boolean = true,
        val script: (Int) -> String
    ) : AiProvider {
        var calls = 0
        val prompts = mutableListOf<String>()
        override suspend fun complete(system: String, user: String, image: AiImage?, json: Boolean): String {
            calls++
            prompts += user
            return script(calls)
        }
    }

    private fun fail(kind: AiErrorKind): Nothing = throw AiException(kind, "boom")

    private fun manager(vararg chain: AiProvider, invalid: MutableList<ProviderType> = mutableListOf()) =
        FallbackManager({ needsImage -> chain.filter { !needsImage || it.supportsImages } }, { invalid += it })

    @Test fun usesFirstProviderWhenItWorks() = runTest {
        val a = Fake(ProviderType.GEMINI) { goodJson }
        val b = Fake(ProviderType.OPENAI) { goodJson }
        val out = manager(a, b).run("s", "u", parse = FoodJsonParser::parse)
        assertTrue(out is AiOutcome.Success)
        assertEquals(ProviderType.GEMINI, (out as AiOutcome.Success).provider)
        assertEquals(0, b.calls)
    }

    @Test fun rateLimitMovesToNextProvider() = runTest {
        val a = Fake(ProviderType.GEMINI) { fail(AiErrorKind.RATE_LIMIT) }
        val b = Fake(ProviderType.OPENAI) { goodJson }
        val out = manager(a, b).run("s", "u", parse = FoodJsonParser::parse) as AiOutcome.Success
        assertEquals(ProviderType.OPENAI, out.provider)
        assertEquals(1, a.calls)
        assertEquals(AiErrorKind.RATE_LIMIT, out.attempts.single().kind)
    }

    @Test fun invalidKeyIsReportedAndSkipped() = runTest {
        val invalid = mutableListOf<ProviderType>()
        val a = Fake(ProviderType.GEMINI) { fail(AiErrorKind.INVALID_KEY) }
        val b = Fake(ProviderType.CLAUDE) { goodJson }
        manager(a, b, invalid = invalid).run("s", "u", parse = FoodJsonParser::parse)
        assertEquals(listOf(ProviderType.GEMINI), invalid)
    }

    @Test fun badJsonIsRetriedOnceWithANudge() = runTest {
        val a = Fake(ProviderType.GEMINI) { n -> if (n == 1) "not json" else goodJson }
        val out = manager(a).run("s", "u", parse = FoodJsonParser::parse)
        assertTrue(out is AiOutcome.Success)
        assertEquals(2, a.calls)
        assertTrue(a.prompts[1].contains("could not be used"))
        assertEquals("u", a.prompts[0])
    }

    @Test fun persistentBadJsonMovesOnAfterTwoTries() = runTest {
        val a = Fake(ProviderType.GEMINI) { "nope" }
        val b = Fake(ProviderType.OPENAI) { goodJson }
        val out = manager(a, b).run("s", "u", parse = FoodJsonParser::parse) as AiOutcome.Success
        assertEquals(2, a.calls)
        assertEquals(ProviderType.OPENAI, out.provider)
    }

    @Test fun noProvidersConfigured() = runTest {
        val out = manager().run("s", "u", parse = FoodJsonParser::parse)
        assertEquals(FailureReason.NO_PROVIDER, (out as AiOutcome.Failure).reason)
    }

    @Test fun networkFailureEverywhereIsTemporary() = runTest {
        val a = Fake(ProviderType.GEMINI) { fail(AiErrorKind.NETWORK) }
        val b = Fake(ProviderType.GROQ) { fail(AiErrorKind.SERVER) }
        val out = manager(a, b).run("s", "u", parse = FoodJsonParser::parse) as AiOutcome.Failure
        assertEquals(FailureReason.TEMPORARY, out.reason)
        assertEquals(2, out.attempts.size)
    }

    @Test fun refusalsEverywhereAreRejected() = runTest {
        val a = Fake(ProviderType.GEMINI) { fail(AiErrorKind.BAD_REQUEST) }
        val out = manager(a).run("s", "u", parse = FoodJsonParser::parse) as AiOutcome.Failure
        assertEquals(FailureReason.REJECTED, out.reason)
    }

    @Test fun imageRequestsSkipTextOnlyProviders() = runTest {
        val text = Fake(ProviderType.GROQ, supportsImages = false) { goodJson }
        val vision = Fake(ProviderType.GEMINI) { goodJson }
        val out = manager(text, vision).run("s", "u", image = AiImage("image/jpeg", "AAAA"), parse = FoodJsonParser::parse)
        assertEquals(ProviderType.GEMINI, (out as AiOutcome.Success).provider)
        assertEquals(0, text.calls)
    }
}
