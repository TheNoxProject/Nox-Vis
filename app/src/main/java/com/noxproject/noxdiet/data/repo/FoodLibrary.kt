package com.noxproject.noxdiet.data.repo

import com.noxproject.noxdiet.core.QueryNormalizer
import com.noxproject.noxdiet.data.db.FoodCache
import com.noxproject.noxdiet.data.db.FoodCacheDao
import com.noxproject.noxdiet.data.db.FoodSeed
import com.noxproject.noxdiet.data.db.FoodSeedDao

/**
 * The offline half of food resolution: the self-learning cache of past AI answers and the
 * bundled seed database of common Indian foods. The AI engine (Phase 3) calls this first,
 * and only goes online when both miss.
 */
class FoodLibrary(
    private val cacheDao: FoodCacheDao,
    private val seedDao: FoodSeedDao,
    private val now: () -> Long = System::currentTimeMillis
) {
    /** The cached estimate for this exact phrase (same food and unit), or null. Counts the hit. */
    suspend fun findCached(query: String): FoodCache? {
        val key = QueryNormalizer.parse(query).key
        if (key.isEmpty()) return null
        val hit = cacheDao.findByKey(key) ?: return null
        cacheDao.bumpHitCount(hit.id)
        return hit
    }

    /** Remembers an AI estimate so the same phrase resolves instantly and offline next time. */
    suspend fun saveToCache(originalQuery: String, resolvedJson: String, provider: String?) {
        val key = QueryNormalizer.parse(originalQuery).key
        if (key.isEmpty()) return
        cacheDao.upsert(
            FoodCache(
                originalQuery = originalQuery.trim(),
                normalizedKey = key,
                resolvedJson = resolvedJson,
                provider = provider,
                createdAt = now()
            )
        )
    }

    /** A bundled food whose name matches the food words of this phrase, or null. */
    suspend fun findSeed(query: String): FoodSeed? {
        val core = QueryNormalizer.parse(query).coreKey
        if (core.isEmpty()) return null
        return seedDao.findByKey(core)
    }

    /** Typeahead helper: bundled foods whose names contain [fragment]. */
    suspend fun searchSeeds(fragment: String, limit: Int = 8): List<FoodSeed> {
        val cleaned = fragment.trim().lowercase()
        if (cleaned.length < 2) return emptyList()
        return seedDao.search(cleaned, limit)
    }
}
