package com.noxproject.noxdiet.data.backup

import com.noxproject.noxdiet.data.db.DayLog
import com.noxproject.noxdiet.data.db.EntrySource
import com.noxproject.noxdiet.data.db.FoodCache
import com.noxproject.noxdiet.data.db.FoodEntry
import com.noxproject.noxdiet.data.db.SavedMeal
import com.noxproject.noxdiet.data.db.WeightLog
import com.noxproject.noxdiet.data.prefs.AppSettings
import com.noxproject.noxdiet.data.prefs.Goal
import com.noxproject.noxdiet.data.prefs.ProviderType
import com.noxproject.noxdiet.data.prefs.Sex
import com.noxproject.noxdiet.data.prefs.TargetOverrides
import com.noxproject.noxdiet.data.prefs.UserProfile
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Makes sure the backup format survives a write and a read, including enum map keys. */
class BackupJsonTest {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun sample() = BackupFile(
        schemaVersion = BackupManager.SCHEMA_VERSION,
        exportedAt = 1_700_000_000_000L,
        settings = AppSettings(
            profile = UserProfile(name = "Priyam", sex = Sex.MALE, goal = Goal.LOSS, weightKg = 78.5f),
            overrides = TargetOverrides(kcal = 2100),
            fallbackOrder = listOf(ProviderType.GROQ, ProviderType.LOCAL),
            models = mapOf(ProviderType.GEMINI to "custom-model", ProviderType.LOCAL to "llama")
        ),
        dayLogs = listOf(
            DayLog(
                id = 1, dateString = "2026-12-17", targetKcal = 2100, targetProtein = 128,
                targetCarbs = 250, targetFat = 70, targetFiber = 29, note = "felt good", waterMl = 1500
            )
        ),
        entries = listOf(
            FoodEntry(
                id = 1, timestamp = 1_700_000_000_000L, dayLogId = 1, rawInput = "2 roti", name = "Roti",
                portion = "2 medium", calories = 170, protein = 6f, carbs = 34f, fat = 2f, fiber = 3f,
                multiplier = 0.5f, source = EntrySource.SEED, isFavorite = true
            )
        ),
        foodCache = listOf(
            FoodCache(
                id = 1, originalQuery = "dal tadka 1 katori", normalizedKey = "dal katori tadka",
                resolvedJson = "{\"items\":[]}", provider = "gemini", hitCount = 3, createdAt = 5L
            )
        ),
        weights = listOf(WeightLog(id = 1, dateString = "2026-12-17", weightKg = 78.5f)),
        savedMeals = listOf(SavedMeal(id = 1, name = "My usual", itemsJson = "[]", createdAt = 7L)),
        apiKeys = null
    )

    @Test
    fun roundTripKeepsEverything() {
        val original = sample()
        val text = json.encodeToString(BackupFile.serializer(), original)
        val restored = json.decodeFromString(BackupFile.serializer(), text)
        assertEquals(original, restored)
    }

    @Test
    fun unknownFieldsFromNewerVersionsAreIgnored() {
        val text = json.encodeToString(BackupFile.serializer(), sample())
            .replaceFirst("{", "{\"someFutureField\":42,")
        val restored = json.decodeFromString(BackupFile.serializer(), text)
        assertEquals(1, restored.entries.size)
    }

    @Test
    fun apiKeysAreAbsentUnlessExported() {
        val text = json.encodeToString(BackupFile.serializer(), sample())
        assertNull(json.decodeFromString(BackupFile.serializer(), text).apiKeys)
    }
}
