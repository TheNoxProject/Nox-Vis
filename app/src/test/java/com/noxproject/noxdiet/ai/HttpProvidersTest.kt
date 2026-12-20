package com.noxproject.noxdiet.ai

import com.noxproject.noxdiet.data.prefs.ProviderType
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class HttpProvidersTest {
    private lateinit var server: MockWebServer
    private val client = OkHttpClient()
    private fun base() = server.url("/").toString()

    @Before fun setUp() { server = MockWebServer(); server.start() }
    @After fun tearDown() { try { server.shutdown() } catch (e: Exception) { } }

    private suspend fun expectError(kind: AiErrorKind, block: suspend () -> Unit) {
        try {
            block()
            fail("expected $kind")
        } catch (e: AiException) {
            assertEquals(kind, e.kind)
        }
    }

    @Test fun openAiRequestAndResponse() = runTest {
        server.enqueue(MockResponse().setBody("""{"choices":[{"message":{"content":"{\"items\":[]}"}}]}"""))
        val p = OpenAiCompatProvider(ProviderType.OPENAI, "sk-secret", "gpt-4o-mini", client, base(), true, true)
        assertEquals("{\"items\":[]}", p.complete("sys", "usr"))
        val req = server.takeRequest()
        assertEquals("/v1/chat/completions", req.path)
        assertEquals("Bearer sk-secret", req.getHeader("Authorization"))
        val body = req.body.readUtf8()
        assertTrue(body.contains("json_object"))
        assertTrue(body.contains("gpt-4o-mini"))
    }

    @Test fun localEndpointAcceptsV1SuffixAndNoKey() = runTest {
        server.enqueue(MockResponse().setBody("""{"choices":[{"message":{"content":"hi"}}]}"""))
        val p = OpenAiCompatProvider(ProviderType.LOCAL, null, "", client, base() + "v1/", false, false)
        assertEquals("hi", p.complete("s", "u"))
        val req = server.takeRequest()
        assertEquals("/v1/chat/completions", req.path)
        assertEquals(null, req.getHeader("Authorization"))
        assertFalse(req.body.readUtf8().contains("response_format"))
    }

    @Test fun chatUrlNormalisation() {
        assertEquals("http://h:1/v1/chat/completions", OpenAiCompatProvider.chatUrl("http://h:1"))
        assertEquals("http://h:1/v1/chat/completions", OpenAiCompatProvider.chatUrl("http://h:1/v1/"))
    }

    @Test fun claudeHeadersAndParsing() = runTest {
        server.enqueue(MockResponse().setBody("""{"content":[{"type":"text","text":"ok"}]}"""))
        val p = ClaudeProvider("ak", "claude-haiku-5-5", client, base())
        assertEquals("ok", p.complete("s", "u", AiImage("image/jpeg", "QUJD")))
        val req = server.takeRequest()
        assertEquals("/v1/messages", req.path)
        assertEquals("ak", req.getHeader("x-api-key"))
        assertEquals("2023-06-01", req.getHeader("anthropic-version"))
        assertTrue(req.body.readUtf8().contains("QUJD"))
    }

    @Test fun geminiPathHeaderAndParsing() = runTest {
        server.enqueue(MockResponse().setBody("""{"candidates":[{"content":{"parts":[{"text":"a"},{"text":"b"}]}}]}"""))
        val p = GeminiProvider("gk", "gemini-2.5-flash", client, base())
        assertEquals("ab", p.complete("s", "u"))
        val req = server.takeRequest()
        assertEquals("/v1beta/models/gemini-2.5-flash:generateContent", req.path)
        assertEquals("gk", req.getHeader("x-goog-api-key"))
    }

    @Test fun emptyGeminiAnswerIsBadResponse() = runTest {
        server.enqueue(MockResponse().setBody("""{"candidates":[]}"""))
        val p = GeminiProvider("gk", "m", client, base())
        expectError(AiErrorKind.BAD_RESPONSE) { p.complete("s", "u") }
    }

    @Test fun statusCodesMapToErrorKinds() = runTest {
        val p = OpenAiCompatProvider(ProviderType.OPENAI, "k", "m", client, base(), true, true)
        val cases = listOf(
            401 to AiErrorKind.INVALID_KEY, 403 to AiErrorKind.INVALID_KEY, 429 to AiErrorKind.RATE_LIMIT,
            404 to AiErrorKind.MODEL_NOT_FOUND, 500 to AiErrorKind.SERVER, 503 to AiErrorKind.SERVER,
            400 to AiErrorKind.BAD_REQUEST
        )
        for ((code, kind) in cases) {
            server.enqueue(MockResponse().setResponseCode(code).setBody("{}"))
            if (code == 503) server.enqueue(MockResponse().setResponseCode(503).setBody("{}")) // the one retry
            expectError(kind) { p.complete("s", "u") }
        }
    }

    @Test fun overloaded503IsRetriedOnce() = runTest {
        server.enqueue(MockResponse().setResponseCode(503).setBody("{}"))
        server.enqueue(MockResponse().setBody("""{"candidates":[{"content":{"parts":[{"text":"ok"}]}}]}"""))
        val p = GeminiProvider("gk", "m", client, base())
        assertEquals("ok", p.complete("s", "u"))
    }

    @Test fun geminiInvalidKeyIs400WithMessage() = runTest {
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"message":"API key not valid."}}"""))
        val p = GeminiProvider("gk", "m", client, base())
        expectError(AiErrorKind.INVALID_KEY) { p.complete("s", "u") }
    }

    @Test fun errorMessagesNeverContainTheKey() = runTest {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"bad key sk-secret-123"}"""))
        val p = OpenAiCompatProvider(ProviderType.OPENAI, "sk-secret-123", "m", client, base(), true, true)
        try {
            p.complete("s", "u")
            fail()
        } catch (e: AiException) {
            assertFalse(e.message!!.contains("sk-secret-123"))
        }
    }

    @Test fun connectionFailureIsNetworkError() = runTest {
        val url = base()
        server.shutdown()
        val p = OpenAiCompatProvider(ProviderType.LOCAL, null, "", client, url, false, false)
        expectError(AiErrorKind.NETWORK) { p.complete("s", "u") }
    }

    @Test fun nonJsonBodyIsBadResponse() = runTest {
        server.enqueue(MockResponse().setBody("<html>proxy</html>"))
        val p = OpenAiCompatProvider(ProviderType.OPENAI, "k", "m", client, base(), true, true)
        expectError(AiErrorKind.BAD_RESPONSE) { p.complete("s", "u") }
    }

    @Test fun freeTextRequestsSkipJsonMode() = runTest {
        server.enqueue(MockResponse().setBody("""{"choices":[{"message":{"content":"hello there"}}]}"""))
        val openAi = OpenAiCompatProvider(ProviderType.OPENAI, "k", "m", client, base(), true, true)
        openAi.complete("s", "u", json = false)
        assertFalse(server.takeRequest().body.readUtf8().contains("response_format"))

        server.enqueue(MockResponse().setBody("""{"candidates":[{"content":{"parts":[{"text":"hello"}]}}]}"""))
        GeminiProvider("k", "m", client, base()).complete("s", "u", json = false)
        assertFalse(server.takeRequest().body.readUtf8().contains("responseMimeType"))
    }
}
