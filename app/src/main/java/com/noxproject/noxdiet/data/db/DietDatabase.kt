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
    version = 2,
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

        /** Add a Migration here whenever [version] goes up. */
        /** 1 to 2: vitamin B12 and D on logged foods, and micronutrients on the bundled foods. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE food_entries ADD COLUMN vitB12 REAL NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE food_entries ADD COLUMN vitD REAL NOT NULL DEFAULT 0")
                for (c in listOf("ironPer100", "calciumPer100", "sodiumPer100", "sugarPer100", "b12Per100", "vitDPer100")) {
                    db.execSQL("ALTER TABLE food_seeds ADD COLUMN $c REAL NOT NULL DEFAULT 0")
                }
            }
        }

        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)

        fun create(context: Context): DietDatabase =
            Room.databaseBuilder(context.applicationContext, DietDatabase::class.java, FILE_NAME)
                .addMigrations(*MIGRATIONS)
                .build()
    }
}
