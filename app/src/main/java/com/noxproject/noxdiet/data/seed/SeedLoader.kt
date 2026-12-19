package com.noxproject.noxdiet.data.seed

import android.content.Context
import androidx.room.withTransaction
import com.noxproject.noxdiet.data.db.DietDatabase
import com.noxproject.noxdiet.data.db.FoodSeed
import com.noxproject.noxdiet.data.prefs.PreferencesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Loads the bundled Indian foods (assets/seed_foods.json) into the database on first run, and
 * again whenever [SEED_VERSION] is raised after the asset is updated.
 */
class SeedLoader(
    private val context: Context,
    private val db: DietDatabase,
    private val prefs: PreferencesManager
) {
    suspend fun ensureLoaded() {
        val loadedVersion = prefs.current().seedVersion
        if (loadedVersion >= SEED_VERSION && db.foodSeedDao().count() > 0) return

        val text = withContext(Dispatchers.IO) {
            context.assets.open(ASSET_NAME).bufferedReader().use { it.readText() }
        }
        val seeds = SeedParser.parse(text).map { it.toEntity() }
        db.withTransaction {
            db.foodSeedDao().deleteAll()
            db.foodSeedDao().insertAll(seeds)
        }
        prefs.setSeedVersion(SEED_VERSION)
    }

    companion object {
        /** Raise this number whenever seed_foods.json changes. */
        const val SEED_VERSION = 3
        const val ASSET_NAME = "seed_foods.json"
    }
}

private fun SeedJson.toEntity() = FoodSeed(
    name = SeedParser.displayName(names),
    searchKeys = SeedParser.searchKeys(names),
    portionLabel = portion,
    portionGrams = grams,
    kcalPer100 = kcal,
    proteinPer100 = protein,
    carbsPer100 = carbs,
    fatPer100 = fat,
    fiberPer100 = fiber,
    ironPer100 = iron,
    calciumPer100 = calcium,
    sodiumPer100 = sodium,
    sugarPer100 = sugar,
    b12Per100 = b12,
    vitDPer100 = d
)
