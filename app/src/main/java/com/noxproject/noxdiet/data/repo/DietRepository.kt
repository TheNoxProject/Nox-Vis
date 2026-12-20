package com.noxproject.noxdiet.data.repo

import com.noxproject.noxdiet.core.DayClock
import com.noxproject.noxdiet.core.resolvedTargets
import com.noxproject.noxdiet.data.db.Confidence
import com.noxproject.noxdiet.data.db.DayLog
import com.noxproject.noxdiet.data.db.DaySummary
import com.noxproject.noxdiet.data.db.DayTotals
import com.noxproject.noxdiet.data.db.DietDatabase
import com.noxproject.noxdiet.data.db.EntrySource
import com.noxproject.noxdiet.data.db.FoodEntry
import com.noxproject.noxdiet.data.db.PendingEntry
import com.noxproject.noxdiet.data.db.SavedMeal
import com.noxproject.noxdiet.data.db.WeightLog
import com.noxproject.noxdiet.data.prefs.PreferencesManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Everything the Home screen needs for one day. */
data class DayState(
    val dayLog: DayLog,
    val entries: List<FoodEntry>,
    val totals: DayTotals
)

/**
 * The one place screens, the widget and the AI engine read and write food data.
 * All dates are logical dates from [DayClock], so the custom day-start hour is respected everywhere.
 */
class DietRepository(
    private val db: DietDatabase,
    private val prefs: PreferencesManager,
    private val clock: () -> Instant = { Instant.now() },
    private val zone: () -> ZoneId = { ZoneId.systemDefault() }
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val dayDao get() = db.dayLogDao()
    private val entryDao get() = db.foodEntryDao()

    // region Days

    /** Today's logical date as yyyy-MM-dd. */
    suspend fun currentDateString(): String =
        DayClock.logicalDateString(clock(), prefs.current().dayStartHour, zone())

    /**
     * Emits the logical date now, and again at every rollover. It also re-checks every
     * 15 minutes, so a changed time zone or clock is picked up.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun logicalDateFlow(): Flow<String> =
        prefs.settings.map { it.dayStartHour }.distinctUntilChanged().flatMapLatest { hour ->
            flow {
                while (true) {
                    val now = clock()
                    val zoneId = zone()
                    emit(DayClock.logicalDateString(now, hour, zoneId))
                    val untilRollover = Duration.between(now, DayClock.nextRollover(now, hour, zoneId)).toMillis()
                    delay(untilRollover.coerceIn(1_000L, MAX_TICK_MS))
                }
            }
        }.distinctUntilChanged()

    /** Finds the day, or creates it with the targets that apply right now. */
    suspend fun getOrCreateDayLog(dateString: String): DayLog {
        dayDao.getByDate(dateString)?.let { return it }
        val targets = prefs.current().resolvedTargets()
        dayDao.insert(
            DayLog(
                dateString = dateString,
                targetKcal = targets.kcal,
                targetProtein = targets.protein,
                targetCarbs = targets.carbs,
                targetFat = targets.fat,
                targetFiber = targets.fiber
            )
        )
        return dayDao.getByDate(dateString) ?: error("Could not create the day log for $dateString")
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeDay(dateString: String): Flow<DayState> =
        flow { emit(getOrCreateDayLog(dateString)) }.flatMapLatest { log ->
            combine(
                dayDao.observeById(log.id).filterNotNull(),
                entryDao.observeForDay(log.id),
                entryDao.observeTotalsForDay(log.id)
            ) { dayLog, entries, totals -> DayState(dayLog, entries, totals) }
        }

    /** The current logical day, following midnight (or day-start) rollover automatically. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeToday(): Flow<DayState> = logicalDateFlow().flatMapLatest { observeDay(it) }

    /** Re-applies the current targets (after the user edits them) to one day. */
    suspend fun applyCurrentTargetsToDay(dateString: String) {
        val log = getOrCreateDayLog(dateString)
        val t = prefs.current().resolvedTargets()
        dayDao.updateTargets(log.id, t.kcal, t.protein, t.carbs, t.fat, t.fiber)
    }

    suspend fun addWater(dateString: String, deltaMl: Int) {
        val log = getOrCreateDayLog(dateString)
        dayDao.addWater(log.id, deltaMl)
    }

    suspend fun setNote(dateString: String, note: String) {
        val log = getOrCreateDayLog(dateString)
        dayDao.setNote(log.id, note.trim())
    }

    fun observeSummaries(fromDate: String, toDate: String): Flow<List<DaySummary>> =
        dayDao.observeSummaries(fromDate, toDate)

    // endregion

    // region Entries

    /**
     * Saves a food on the logical day that [timestamp] belongs to. The draft's id and dayLogId are
     * ignored. Returns the new entry id.
     */
    suspend fun addEntry(draft: FoodEntry, timestamp: Long = clock().toEpochMilli()): Long {
        val log = getOrCreateDayLog(dateStringFor(timestamp))
        return entryDao.insert(draft.copy(id = 0, timestamp = timestamp, dayLogId = log.id))
    }

    /**
     * Adds a food to a chosen day. Today keeps the real time. A past day gets a time around noon,
     * one minute after the last food already there, so the order of entries stays as logged.
     */
    suspend fun addEntryOnDate(draft: FoodEntry, dateString: String): Long {
        if (dateString.isBlank() || dateString == currentDateString()) return addEntry(draft)
        val hour = prefs.current().dayStartHour
        val existing = dayDao.getByDate(dateString)?.let { entryDao.getForDay(it.id).size } ?: 0
        val base = LocalDate.parse(dateString).atTime(hour, 0).plusHours(12).plusMinutes(existing.toLong())
        return addEntry(draft, base.atZone(zone()).toInstant().toEpochMilli())
    }

    suspend fun updateEntry(entry: FoodEntry) = entryDao.update(entry)

    /** Deletes an entry. Keep the returned object so the UI can offer Undo through [restoreEntry]. */
    suspend fun deleteEntry(entry: FoodEntry): FoodEntry {
        entryDao.delete(entry)
        return entry
    }

    /** Puts a deleted entry back exactly as it was (same id and day). */
    suspend fun restoreEntry(entry: FoodEntry) {
        entryDao.insert(entry)
    }

    suspend fun setMultiplier(entryId: Long, multiplier: Float) =
        entryDao.setMultiplier(entryId, multiplier.coerceIn(0.1f, 20f))

    /** Pins or unpins a food by name, so it appears in the quick-add chips. */
    suspend fun setFavorite(entry: FoodEntry, favorite: Boolean) =
        entryDao.setFavoriteByName(entry.name, favorite)

    fun observeFavorites(): Flow<List<FoodEntry>> = entryDao.observeFavorites()

    fun observeRecent(limit: Int = 12): Flow<List<FoodEntry>> = entryDao.observeRecent(limit)

    suspend fun copyEntryToToday(entryId: Long): Long? {
        val entry = entryDao.getById(entryId) ?: return null
        return addEntry(entry)
    }

    /** Copies yesterday's foods to today. Returns how many were copied. */
    suspend fun copyYesterdayToToday(): Int {
        val yesterday = LocalDate.parse(currentDateString()).minusDays(1).toString()
        val log = dayDao.getByDate(yesterday) ?: return 0
        val entries = entryDao.getForDay(log.id)
        val base = clock().toEpochMilli()
        entries.forEachIndexed { index, entry -> addEntry(entry, base + index) }
        return entries.size
    }

    // endregion

    // region Weight

    suspend fun logWeight(dateString: String, weightKg: Float) {
        weightDao().upsert(WeightLog(dateString = dateString, weightKg = weightKg))
    }

    fun observeWeights(limit: Int = 90): Flow<List<WeightLog>> = weightDao().observeRecent(limit)

    // endregion

    // region Saved meals

    fun observeSavedMeals(): Flow<List<SavedMeal>> = db.savedMealDao().observeAll()

    suspend fun saveMeal(name: String, entries: List<FoodEntry>): Long {
        val items = entries.map { it.toMealItem() }
        return db.savedMealDao().insert(
            SavedMeal(
                name = name.trim(),
                itemsJson = json.encodeToString(items),
                createdAt = clock().toEpochMilli()
            )
        )
    }

    suspend fun deleteSavedMeal(meal: SavedMeal) = db.savedMealDao().delete(meal)

    /** Logs every food in a saved meal now. Returns how many entries were added. */
    suspend fun logSavedMeal(meal: SavedMeal, dateString: String? = null): Int {
        val items = runCatching { json.decodeFromString<List<MealItem>>(meal.itemsJson) }.getOrDefault(emptyList())
        val base = clock().toEpochMilli()
        items.forEachIndexed { index, item ->
            if (dateString.isNullOrBlank()) addEntry(item.toDraftEntry(), base + index)
            else addEntryOnDate(item.toDraftEntry(), dateString)
        }
        return items.size
    }

    // endregion

    // region Offline queue

    suspend fun enqueuePending(rawInput: String): Long =
        db.pendingEntryDao().insert(PendingEntry(rawInput = rawInput.trim(), timestamp = clock().toEpochMilli()))

    fun observePendingCount(): Flow<Int> = db.pendingEntryDao().observePendingCount()

    suspend fun pendingEntries(): List<PendingEntry> = db.pendingEntryDao().getPending()

    suspend fun updatePending(entry: PendingEntry) = db.pendingEntryDao().update(entry)

    suspend fun deletePending(entry: PendingEntry) = db.pendingEntryDao().delete(entry)

    // endregion

    private fun weightDao() = db.weightLogDao()

    private suspend fun dateStringFor(timestamp: Long): String =
        DayClock.logicalDateString(Instant.ofEpochMilli(timestamp), prefs.current().dayStartHour, zone())

    private companion object {
        const val MAX_TICK_MS = 15L * 60L * 1000L
    }
}

/** A food inside a saved meal, stored as JSON in SavedMeal.itemsJson. */
@kotlinx.serialization.Serializable
data class MealItem(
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
    val multiplier: Float = 1f
)

fun FoodEntry.toMealItem() = MealItem(
    name = name, portion = portion, calories = calories, protein = protein, carbs = carbs,
    fat = fat, fiber = fiber, iron = iron, calcium = calcium, sodium = sodium, sugar = sugar,
    vitB12 = vitB12, vitD = vitD, multiplier = multiplier
)

/** A draft entry; DietRepository.addEntry fills in the real id, timestamp and day. */
fun MealItem.toDraftEntry() = FoodEntry(
    timestamp = 0L,
    dayLogId = 0L,
    rawInput = name,
    name = name,
    portion = portion,
    calories = calories,
    protein = protein,
    carbs = carbs,
    fat = fat,
    fiber = fiber,
    iron = iron,
    calcium = calcium,
    sodium = sodium,
    sugar = sugar,
    vitB12 = vitB12,
    vitD = vitD,
    multiplier = multiplier,
    source = EntrySource.MANUAL,
    confidence = Confidence.HIGH
)
