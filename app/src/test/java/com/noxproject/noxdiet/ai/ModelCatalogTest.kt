package com.noxproject.noxdiet.ai

import com.noxproject.noxdiet.data.prefs.ProviderType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelCatalogTest {
    private fun obj(s: String) = Json.parseToJsonElement(s) as JsonObject

    @Test
    fun geminiListKeepsOnlyChatModels() {
        val ids = ModelCatalog.parseGemini(obj("""{"models":[
            {"name":"models/gemini-2.5-flash","supportedGenerationMethods":["generateContent","countTokens"]},
            {"name":"models/gemini-embedding-001","supportedGenerationMethods":["embedContent"]},
            {"name":"models/gemini-2.5-flash-preview-tts","supportedGenerationMethods":["generateContent"]},
            {"name":"models/text-bison","supportedGenerationMethods":["generateContent"]}]}"""))
        assertEquals(listOf("gemini-2.5-flash"), ids)
    }

    @Test
    fun openAiAndGroqListsDropNonChatModels() {
        val openAi = ModelCatalog.parseData(obj("""{"data":[{"id":"gpt-4o-mini"},{"id":"text-embedding-3-small"},{"id":"whisper-1"},{"id":"o3-mini"},{"id":"gpt-4o-audio-preview"}]}"""), ProviderType.OPENAI)
        assertEquals(listOf("gpt-4o-mini", "o3-mini"), openAi)
        val groq = ModelCatalog.parseData(obj("""{"data":[{"id":"llama-3.3-70b-versatile"},{"id":"whisper-large-v3"},{"id":"meta-llama/llama-guard-4-12b"}]}"""), ProviderType.GROQ)
        assertEquals(listOf("llama-3.3-70b-versatile"), groq)
    }

    @Test
    fun picksTheNewestFastModel() {
        assertEquals("gemini-3-flash", ModelCatalog.pick(ProviderType.GEMINI, listOf("gemini-2.5-flash", "gemini-3-flash", "gemini-3-pro", "gemini-3-flash-lite")))
        assertEquals("gpt-4.1-mini", ModelCatalog.pick(ProviderType.OPENAI, listOf("gpt-4o-mini", "gpt-4.1-mini", "gpt-4.1")))
        assertEquals("llama-3.3-70b-versatile", ModelCatalog.pick(ProviderType.GROQ, listOf("openai/gpt-oss-20b", "llama-3.3-70b-versatile")))
        assertEquals("claude-haiku-5-5", ModelCatalog.pick(ProviderType.CLAUDE, listOf("claude-sonnet-5-5", "claude-haiku-5-5", "claude-3-5-haiku-20241022")))
    }

    @Test
    fun fallsBackToTheFirstModelWhenNothingMatches() {
        assertEquals("something", ModelCatalog.pick(ProviderType.GEMINI, listOf("something", "other")))
        assertEquals(null, ModelCatalog.pick(ProviderType.GEMINI, emptyList()))
    }

    @Test
    fun containsIgnoresTheModelsPrefix() {
        assertTrue(ModelCatalog.contains(listOf("gemini-2.5-flash"), "models/gemini-2.5-flash"))
        assertFalse(ModelCatalog.contains(listOf("gemini-2.5-flash"), "gemini-1.5-flash"))
    }

    @Test
    fun modelsUrlHandlesVersionedAndPlainBases() {
        assertEquals("https://api.groq.com/openai/v1/models", ModelCatalog.modelsUrl("https://api.groq.com/openai/"))
        assertEquals("http://10.0.0.5:1234/v1/models", ModelCatalog.modelsUrl("http://10.0.0.5:1234/v1/"))
    }

    @Test
    fun rankPutsFastModelsFirstAndKeepsUnknownNames() {
        val ranked = ModelCatalog.rank(ProviderType.GEMINI, listOf("gemini-4-pro", "gemini-4-hydrogen", "gemini-4-flash", "gemini-4-flash-lite"))
        assertEquals("gemini-4-flash", ranked.first())
        assertEquals("gemini-4-pro", ranked.last())
        assertTrue("gemini-4-hydrogen" in ranked)
        assertEquals(4, ranked.size)
    }
}
