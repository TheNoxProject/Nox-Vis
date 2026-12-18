package com.noxproject.noxdiet.ai

import com.noxproject.noxdiet.data.db.FoodEntry
import com.noxproject.noxdiet.data.db.PendingEntry
import com.noxproject.noxdiet.data.repo.DietRepository

/** The slice of storage the offline queue needs. Lets tests run without a database. */
interface PendingStore {
    suspend fun pending(): List<PendingEntry>
    suspend fun update(entry: PendingEntry)
    suspend fun delete(entry: PendingEntry)
    suspend fun add(draft: FoodEntry, timestamp: Long)
}

class RepositoryPendingStore(private val repository: DietRepository) : PendingStore {
    override suspend fun pending() = repository.pendingEntries()
    override suspend fun update(entry: PendingEntry) = repository.updatePending(entry)
    override suspend fun delete(entry: PendingEntry) = repository.deletePending(entry)
    override suspend fun add(draft: FoodEntry, timestamp: Long) {
        repository.addEntry(draft, timestamp)
    }
}

data class ProcessReport(
    val resolved: Int,
    /** Gave up after repeated refusals; kept in the queue marked failed for manual entry. */
    val failed: Int,
    /** Still waiting. */
    val remaining: Int,
    /** Stopped because the network or providers are unavailable. Worth retrying later. */
    val offline: Boolean,
    /** Stopped because no provider is set up. Retrying will not help until the user adds a key. */
    val noProvider: Boolean
)

/**
 * Works through phrases saved while offline. Entries are logged on the day and time they were
 * typed, not when the connection came back.
 */
class PendingProcessor(
    private val store: PendingStore,
    private val resolver: FoodResolver,
    private val maxAttempts: Int = 3
) {
    suspend fun processAll(): ProcessReport {
        val items = store.pending()
        var resolved = 0
        var failed = 0
        var handled = 0
        var offline = false
        var noProvider = false

        for (item in items) {
            val result = resolver.resolveSegment(item.rawInput, queueOnTemporary = false)
            if (result is SegmentResult.Found) {
                result.drafts.forEach { store.add(it, item.timestamp) }
                store.delete(item)
                resolved++
                handled++
                continue
            }
            if (result is SegmentResult.Queued) {
                offline = true
                break
            }
            if (result is SegmentResult.Failed && result.reason == ResolveFailure.NO_PROVIDER) {
                noProvider = true
                break
            }
            val attempts = item.attempts + 1
            if (attempts >= maxAttempts) {
                store.update(item.copy(attempts = attempts, status = PendingEntry.STATUS_FAILED))
                failed++
                handled++
            } else {
                store.update(item.copy(attempts = attempts))
            }
        }
        return ProcessReport(resolved, failed, items.size - resolved - failed, offline, noProvider)
    }
}
