package com.noxproject.noxdiet.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

/**
 * The app database. Schema JSON files are exported to app/schemas (see build.gradle.kts), so every
 * future version can ship with a migration and a migration test. The database is never wiped
 * silently: there is no fallbackToDestructiveMigration.
 */
@Database(
    entities = [
        DayLog::class,
        FoodEntry::class,
        FoodCache::class,
        WeightLog::class,
        SavedMeal::class,
        PendingEntry::class,
        FoodSeed::class
    ],
    version = 1,
    exportSchema = true
)
abstract class DietDatabase : RoomDatabase() {
    abstract fun dayLogDao(): DayLogDao
    abstract fun foodEntryDao(): FoodEntryDao
    abstract fun foodCacheDao(): FoodCacheDao
    abstract fun weightLogDao(): WeightLogDao
    abstract fun savedMealDao(): SavedMealDao
    abstract fun pendingEntryDao(): PendingEntryDao
    abstract fun foodSeedDao(): FoodSeedDao

    companion object {
        const val FILE_NAME = "nox_diet.db"

        /** Add a Migration here whenever [version] goes up. Version 1 has none. */
        val MIGRATIONS: Array<Migration> = emptyArray()

        fun create(context: Context): DietDatabase =
            Room.databaseBuilder(context.applicationContext, DietDatabase::class.java, FILE_NAME)
                .addMigrations(*MIGRATIONS)
                .build()
    }
}
