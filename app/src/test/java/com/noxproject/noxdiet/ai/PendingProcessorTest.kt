package com.noxproject.noxdiet.ai

import com.noxproject.noxdiet.core.QueryNormalizer
import com.noxproject.noxdiet.data.db.FoodCache
import com.noxproject.noxdiet.data.db.FoodEntry
import com.noxproject.noxdiet.data.db.FoodSeed
import com.noxproject.noxdiet.data.db.PendingEntry
import com.noxproject.noxdiet.data.prefs.CookingStyle
import com.noxproject.noxdiet.data.prefs.ProviderType
import com.noxproject.noxdiet.data.repo.FoodLookup
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingProcessorTest {
    private class Store(items: List<PendingEntry>) : PendingStore {
        val queue = items.toMutableList()
        val added = mutableListOf<Pair<FoodEntry, Long>>()
        override suspend fun pending() = queue.filter { it.status == PendingEntry.STATUS_PENDING }
        override suspend fun update(entry: PendingEntry) { queue[queue.indexOfFirst { it.id == entry.id }] = entry }
        override suspend fun delete(entry: PendingEntry) { queue.removeAll { it.id == entry.id } }
        override suspend fun add(draft: FoodEntry, timestamp: Long) { added += draft to timestamp }
    }

    private class EmptyLibrary : FoodLookup {
        val cache = mutableMapOf<String, FoodCache>()
        override suspend fun findCached(query: String) = cache[QueryNormalizer.parse(query).key]
        override suspend fun saveToCache(originalQuery: String, resolvedJson: String, provider: String?) {
            val key = QueryNormalizer.parse(originalQuery).key
            cache[key] = FoodCache(1, originalQuery, key, resolvedJson, provider, 0, 0L)
        }
        override suspend fun findSeed(query: String): FoodSeed? = null
    }

    private val good = """{"items":[{"name":"Chai","portion":"1 cup","calories":90,"protein":2,"carbs":12,"fat":3,"fiber":0}]}"""

    private class Provider(val reply: (String) -> String) : AiProvider {
        override val type = ProviderType.GROQ
        override val supportsImages = false
        override suspend fun complete(system: String, user: String, image: AiImage?, json: Boolean) = reply(user)
    }

    private fun processor(store: Store, provider: Provider?, queued: MutableList<String> = mutableListOf()) =
        PendingProcessor(
            store,
            FoodResolver(
                EmptyLibrary(),
                FallbackManager({ if (provider == null) emptyList() else listOf(provider) }),
                { CookingStyle.NORMAL },
                { queued += it }
            )
        )

    private fun pending(id: Long, text: String, ts: Long = 1000L * id, attempts: Int = 0) =
        PendingEntry(id = id, rawInput = text, timestamp = ts, attempts = attempts)

    @Test fun resolvedFoodsKeepTheirOriginalTimestamp() = runTest {
        val store = Store(listOf(pending(1, "chai", ts = 5000L), pending(2, "paneer", ts = 7000L)))
        val report = processor(store, Provider { good }).processAll()
        assertEquals(2, report.resolved)
        assertEquals(0, report.remaining)
        assertTrue(store.queue.isEmpty())
        assertEquals(listOf(5000L, 7000L), store.added.map { it.second })
    }

    @Test fun stoppingOfflineKeepsEverythingAndDoesNotRequeue() = runTest {
        val store = Store(listOf(pending(1, "chai"), pending(2, "paneer")))
        val queued = mutableListOf<String>()
        val report = processor(store, Provider { throw AiException(AiErrorKind.NETWORK, "offline") }, queued).processAll()
        assertTrue(report.offline)
        assertEquals(2, report.remaining)
        assertEquals(2, store.queue.size)
        assertTrue(queued.isEmpty())
    }

    @Test fun missingProviderStopsWithoutCountingAnAttempt() = runTest {
        val store = Store(listOf(pending(1, "chai")))
        val report = processor(store, null).processAll()
        assertTrue(report.noProvider)
        assertFalse(report.offline)
        assertEquals(0, store.queue.single().attempts)
    }

    @Test fun repeatedRefusalsMarkTheEntryFailed() = runTest {
        val store = Store(listOf(pending(1, "chai", attempts = 2)))
        val report = processor(store, Provider { throw AiException(AiErrorKind.BAD_REQUEST, "no") }).processAll()
        assertEquals(1, report.failed)
        assertEquals(PendingEntry.STATUS_FAILED, store.queue.single().status)
    }

    @Test fun firstRefusalJustCountsAnAttempt() = runTest {
        val store = Store(listOf(pending(1, "chai")))
        val report = processor(store, Provider { throw AiException(AiErrorKind.BAD_REQUEST, "no") }).processAll()
        assertEquals(1, report.remaining)
        assertEquals(1, store.queue.single().attempts)
        assertEquals(PendingEntry.STATUS_PENDING, store.queue.single().status)
    }
}
