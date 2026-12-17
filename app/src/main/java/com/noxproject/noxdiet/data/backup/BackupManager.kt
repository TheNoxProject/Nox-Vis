package com.noxproject.noxdiet.data.backup

import androidx.room.withTransaction
import com.noxproject.noxdiet.data.db.DayLog
import com.noxproject.noxdiet.data.db.DietDatabase
import com.noxproject.noxdiet.data.db.FoodCache
import com.noxproject.noxdiet.data.db.FoodEntry
import com.noxproject.noxdiet.data.db.SavedMeal
import com.noxproject.noxdiet.data.db.WeightLog
import com.noxproject.noxdiet.data.prefs.AppSettings
import com.noxproject.noxdiet.data.prefs.PreferencesManager
import com.noxproject.noxdiet.data.prefs.ProviderType
import com.noxproject.noxdiet.data.prefs.SecureKeyStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeParseException

/** The whole backup file. API keys are only present if the user chose to include them. */
@Serializable
data class BackupFile(
    val schemaVersion: Int,
    val exportedAt: Long,
    val settings: AppSettings,
    val dayLogs: List<DayLog> = emptyList(),
    val entries: List<FoodEntry> = emptyList(),
    val foodCache: List<FoodCache> = emptyList(),
    val weights: List<WeightLog> = emptyList(),
    val savedMeals: List<SavedMeal> = emptyList(),
    val apiKeys: Map<String, String>? = null
)

/** What a backup file contains, shown to the user before they import it. */
data class BackupPreview(
    val schemaVersion: Int,
    val exportedAt: Long,
    val days: Int,
    val entries: Int,
    val weights: Int,
    val savedMeals: Int,
    val includesApiKeys: Boolean
)

data class ImportResult(
    val daysAdded: Int,
    val entriesAdded: Int,
    val weightsAdded: Int,
    val mealsAdded: Int
)

enum class ImportMode {
    /** Wipe food data and settings, then load the backup. */
    REPLACE,

    /** Keep what is on the device and add the days, entries, weights and meals that are missing. */
    MERGE
}

/** Thrown with a message that is safe to show the user. */
class BackupException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Export and import of all user data as JSON, plus a read-only CSV export of the food log. */
class BackupManager(
    private val db: DietDatabase,
    private val prefs: PreferencesManager,
    private val keyStore: SecureKeyStore,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
    private val now: () -> Long = System::currentTimeMillis
) {
    suspend fun exportJson(includeKeys: Boolean): String {
        val file = BackupFile(
            schemaVersion = SCHEMA_VERSION,
            exportedAt = now(),
            settings = prefs.current(),
            dayLogs = db.dayLogDao().getAll(),
            entries = db.foodEntryDao().getAll(),
            foodCache = db.foodCacheDao().getAll(),
            weights = db.weightLogDao().getAll(),
            savedMeals = db.savedMealDao().getAll(),
            apiKeys = if (includeKeys) keyStore.allKeys() else null
        )
        return json.encodeToString(BackupFile.serializer(), file)
    }

    /** Parses and validates backup text. Throws [BackupException] if it is not a usable backup. */
    fun parse(text: String): BackupFile {
        val file = try {
            json.decodeFromString(BackupFile.serializer(), text)
        } catch (e: SerializationException) {
            throw BackupException("This file is not a valid Nox Diet backup.", e)
        } catch (e: IllegalArgumentException) {
            throw BackupException("This file is not a valid Nox Diet backup.", e)
        }
        if (file.schemaVersion > SCHEMA_VERSION) {
            throw BackupException("This backup was made by a newer version of Nox Diet. Please update the app first.")
        }
        try {
            file.dayLogs.forEach { LocalDate.parse(it.dateString) }
            file.weights.forEach { LocalDate.parse(it.dateString) }
        } catch (e: DateTimeParseException) {
            throw BackupException("This backup contains an invalid date.", e)
        }
        return file
    }

    fun preview(file: BackupFile) = BackupPreview(
        schemaVersion = file.schemaVersion,
        exportedAt = file.exportedAt,
        days = file.dayLogs.size,
        entries = file.entries.size,
        weights = file.weights.size,
        savedMeals = file.savedMeals.size,
        includesApiKeys = !file.apiKeys.isNullOrEmpty()
    )

    suspend fun import(file: BackupFile, mode: ImportMode, includeKeys: Boolean): ImportResult {
        val result = when (mode) {
            ImportMode.REPLACE -> replaceAll(file)
            ImportMode.MERGE -> mergeInto(file)
        }
        val keys = file.apiKeys
        if (includeKeys && keys != null) {
            keys.forEach { (id, value) -> ProviderType.fromId(id)?.let { keyStore.setKey(it, value) } }
        }
        return result
    }

    private suspend fun replaceAll(file: BackupFile): ImportResult {
        val days = file.dayLogs.distinctBy { it.dateString }
        val dayIds = days.map { it.id }.toSet()
        val entries = file.entries.filter { it.dayLogId in dayIds }
        db.withTransaction {
            db.foodEntryDao().deleteAll()
            db.dayLogDao().deleteAll()
            db.foodCacheDao().deleteAll()
            db.weightLogDao().deleteAll()
            db.savedMealDao().deleteAll()
            db.dayLogDao().insertAll(days)
            db.foodEntryDao().insertAll(entries)
            db.foodCacheDao().insertAll(file.foodCache)
            db.weightLogDao().insertAll(file.weights.distinctBy { it.dateString })
            db.savedMealDao().insertAll(file.savedMeals)
        }
        prefs.restore(file.settings)
        return ImportResult(days.size, entries.size, file.weights.size, file.savedMeals.size)
    }

    private suspend fun mergeInto(file: BackupFile): ImportResult {
        var daysAdded = 0
        var entriesAdded = 0
        var weightsAdded = 0
        var mealsAdded = 0
        db.withTransaction {
            val dayDao = db.dayLogDao()
            val entryDao = db.foodEntryDao()
            val idMap = HashMap<Long, Long>()
            for (day in file.dayLogs.distinctBy { it.dateString }) {
                val existing = dayDao.getByDate(day.dateString)
                if (existing != null) {
                    idMap[day.id] = existing.id
                } else {
                    dayDao.insert(day.copy(id = 0))
                    idMap[day.id] = dayDao.getByDate(day.dateString)?.id ?: continue
                    daysAdded++
                }
            }
            val knownKeys = HashSet<String>()
            for (newId in idMap.values.toSet()) {
                entryDao.getForDay(newId).forEach { knownKeys += entryKey(newId, it) }
            }
            for (entry in file.entries) {
                val dayId = idMap[entry.dayLogId] ?: continue
                if (!knownKeys.add(entryKey(dayId, entry))) continue
                entryDao.insert(entry.copy(id = 0, dayLogId = dayId))
                entriesAdded++
            }
            db.foodCacheDao().insertAll(file.foodCache.map { it.copy(id = 0) })
            val weightDao = db.weightLogDao()
            val knownWeightDates = weightDao.getAll().map { it.dateString }.toHashSet()
            for (weight in file.weights) {
                if (knownWeightDates.add(weight.dateString)) {
                    weightDao.upsert(weight.copy(id = 0))
                    weightsAdded++
                }
            }
            val mealDao = db.savedMealDao()
            val knownMealNames = mealDao.getAll().map { it.name.lowercase() }.toHashSet()
            for (meal in file.savedMeals) {
                if (knownMealNames.add(meal.name.lowercase())) {
                    mealDao.insert(meal.copy(id = 0))
                    mealsAdded++
                }
            }
        }
        return ImportResult(daysAdded, entriesAdded, weightsAdded, mealsAdded)
    }

    private fun entryKey(dayId: Long, e: FoodEntry) = "$dayId|${e.timestamp}|${e.name}"

    /** The food log as CSV text, newest day last. Nutrient values include each entry's multiplier. */
    suspend fun exportCsv(): String {
        val dates = db.dayLogDao().getAll().associate { it.id to it.dateString }
        val zoneId = zone()
        val rows = db.foodEntryDao().getAll().mapNotNull { e ->
            val date = dates[e.dayLogId] ?: return@mapNotNull null
            val m = e.multiplier.toDouble()
            val time = Instant.ofEpochMilli(e.timestamp).atZone(zoneId).toLocalTime()
                .withSecond(0).withNano(0).toString()
            CsvRow(
                date = date,
                time = time,
                name = e.name,
                portion = e.portion,
                multiplier = m,
                kcal = e.calories * m,
                protein = e.protein * m,
                carbs = e.carbs * m,
                fat = e.fat * m,
                fiber = e.fiber * m,
                iron = e.iron * m,
                calcium = e.calcium * m,
                sodium = e.sodium * m,
                sugar = e.sugar * m,
                source = e.source,
                confidence = e.confidence,
                category = e.category.orEmpty()
            )
        }.sortedWith(compareBy({ it.date }, { it.time }))
        return CsvWriter.toCsv(rows)
    }

    companion object {
        const val SCHEMA_VERSION = 1

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
        }
    }
}
