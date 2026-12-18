package com.noxproject.noxdiet.ai

import com.noxproject.noxdiet.core.QueryNormalizer
import com.noxproject.noxdiet.data.db.EntrySource
import com.noxproject.noxdiet.data.db.FoodCache
import com.noxproject.noxdiet.data.db.FoodSeed
import com.noxproject.noxdiet.data.prefs.CookingStyle
import com.noxproject.noxdiet.data.prefs.ProviderType
import com.noxproject.noxdiet.data.repo.FoodLookup
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FoodResolverTest {
    private class FakeLibrary(val seeds: Map<String, FoodSeed> = emptyMap()) : FoodLookup {
        val cache = mutableMapOf<String, FoodCache>()
        override suspend fun findCached(query: String) = cache[QueryNormalizer.parse(query).key]
        override suspend fun saveToCache(originalQuery: String, resolvedJson: String, provider: String?) {
            val key = QueryNormalizer.parse(originalQuery).key
            cache[key] = FoodCache(1, originalQuery, key, resolvedJson, provider, 0, 0L)
        }
        override suspend fun findSeed(query: String) = seeds[QueryNormalizer.parse(query).coreKey]
    }

    private class FakeProvider(val reply: () -> String) : AiProvider {
        override val type = ProviderType.GEMINI
        override val supportsImages = true
        var calls = 0
        val users = mutableListOf<String>()
        override suspend fun complete(system: String, user: String, image: AiImage?, json: Boolean): String {
            calls++; users += user; return reply()
        }
    }

    private val rotiSeed = FoodSeed(1, "Roti", "|roti|chapati|", "1 medium roti", 30f, 285f, 9.5f, 55f, 3f, 5f)
    private val dalSeed = FoodSeed(2, "Dal tadka", "|dal tadka|", "1 katori", 150f, 120f, 6f, 15f, 4f, 3f)
    private val seeds = mapOf("roti" to rotiSeed, "dal tadka" to dalSeed)

    private val aiReply = """{"items":[{"name":"Paneer bhurji","portion":"1 katori","calories":250,"protein":14,"carbs":6,"fat":19,"fiber":1}]}"""

    private fun resolver(
        provider: FakeProvider?, library: FakeLibrary = FakeLibrary(seeds), queued: MutableList<String> = mutableListOf()
    ) = FoodResolver(
        library = library,
        fallback = FallbackManager({ if (provider == null) emptyList() else listOf(provider) }),
        cookingStyle = { CookingStyle.NORMAL },
        enqueue = { queued += it }
    )

    @Test fun seedMatchNeedsNoAi() = runTest {
        val p = FakeProvider { aiReply }
        val r = resolver(p).resolveSegment("2 roti") as SegmentResult.Found
        assertEquals(EntrySource.SEED, r.source)
        assertEquals(2f, r.drafts.single().multiplier, 0f)
        assertEquals(86, r.drafts.single().calories) // 285 kcal per 100 g, 30 g roti
        assertEquals(0, p.calls)
    }

    @Test fun seedUsedWhenUnitMatchesItsPortion() = runTest {
        val r = resolver(FakeProvider { aiReply }).resolveSegment("dal tadka 1 katori") as SegmentResult.Found
        assertEquals(EntrySource.SEED, r.source)
        assertEquals("1 katori", r.drafts.single().portion)
    }

    @Test fun seedSkippedWhenUnitDiffers() = runTest {
        val p = FakeProvider { aiReply }
        val r = resolver(p).resolveSegment("1 glass dal tadka") as SegmentResult.Found
        assertEquals(EntrySource.AI, r.source)
        assertEquals(1, p.calls)
    }

    @Test fun sizeWordsSkipTheSeed() = runTest {
        val p = FakeProvider { aiReply }
        val r = resolver(p).resolveSegment("large roti") as SegmentResult.Found
        assertEquals(EntrySource.AI, r.source)
    }

    @Test fun gramsScaleFromPer100() = runTest {
        val r = resolver(FakeProvider { aiReply }).resolveSegment("150 g roti") as SegmentResult.Found
        val d = r.drafts.single()
        assertEquals(1.5f, d.multiplier, 0.001f)
        assertEquals(285, d.calories)
        assertEquals("100 g", d.portion)
    }

    @Test fun aiAnswerIsCachedAndReusedWithoutAnotherCall() = runTest {
        val p = FakeProvider { aiReply }
        val lib = FakeLibrary()
        val res = resolver(p, lib)
        val first = res.resolveSegment("paneer bhurji katori") as SegmentResult.Found
        assertEquals(EntrySource.AI, first.source)
        assertEquals("gemini", first.provider)
        val second = res.resolveSegment("2 katori paneer bhurji") as SegmentResult.Found
        assertEquals(EntrySource.CACHE, second.source)
        assertEquals(2f, second.drafts.single().multiplier, 0f)
        assertEquals(1, p.calls)
        assertTrue(p.users.single().contains("1 katori"))
    }

    @Test fun offlineFailureQueuesThePhrase() = runTest {
        val queued = mutableListOf<String>()
        val p = FakeProvider { throw AiException(AiErrorKind.NETWORK, "offline") }
        val r = resolver(p, FakeLibrary(), queued).resolveSegment("paneer bhurji")
        assertTrue(r is SegmentResult.Queued)
        assertEquals(listOf("paneer bhurji"), queued)
    }

    @Test fun noProviderIsReportedNotQueued() = runTest {
        val queued = mutableListOf<String>()
        val r = resolver(null, FakeLibrary(), queued).resolveSegment("paneer bhurji")
        assertEquals(ResolveFailure.NO_PROVIDER, (r as SegmentResult.Failed).reason)
        assertTrue(queued.isEmpty())
    }

    @Test fun rejectedByEveryProviderAsksForManualEntry() = runTest {
        val p = FakeProvider { throw AiException(AiErrorKind.BAD_REQUEST, "no") }
        val r = resolver(p).resolveSegment("paneer bhurji")
        assertEquals(ResolveFailure.ALL_FAILED, (r as SegmentResult.Failed).reason)
    }

    @Test fun numberOnlyInputIsUnreadable() = runTest {
        val r = resolver(FakeProvider { aiReply }).resolveSegment("2")
        assertEquals(ResolveFailure.UNREADABLE, (r as SegmentResult.Failed).reason)
    }

    @Test fun sentencesSplitIntoPhrases() {
        assertEquals(
            listOf("2 roti", "1 katori dal", "chai", "biscuit"),
            FoodResolver.split("2 roti aur 1 katori dal, chai and biscuit")
        )
        assertEquals(listOf("dal chawal"), FoodResolver.split("  dal chawal "))
    }
}
