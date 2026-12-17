package com.noxproject.noxdiet.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Calorie and macro totals for one day, with each entry's multiplier applied. */
data class DayTotals(
    val kcal: Double = 0.0,
    val protein: Double = 0.0,
    val carbs: Double = 0.0,
    val fat: Double = 0.0,
    val fiber: Double = 0.0
)

/** One row of the History list: a day, its targets and its totals. */
data class DaySummary(
    val dateString: String,
    val targetKcal: Int,
    val targetProtein: Int,
    val waterMl: Int,
    val note: String,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val fiber: Double
)

@Dao
interface DayLogDao {
    /** IGNORE, never REPLACE: replacing a day would cascade-delete its entries. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(log: DayLog): Long

    /** Used only by backup restore, after all tables were cleared. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(logs: List<DayLog>): List<Long>

    @Update
    suspend fun update(log: DayLog)

    @Query("SELECT * FROM day_logs WHERE dateString = :dateString LIMIT 1")
    suspend fun getByDate(dateString: String): DayLog?

    @Query("SELECT * FROM day_logs WHERE id = :id")
    fun observeById(id: Long): Flow<DayLog?>

    @Query("SELECT * FROM day_logs ORDER BY dateString ASC")
    suspend fun getAll(): List<DayLog>

    @Query("DELETE FROM day_logs")
    suspend fun deleteAll()

    @Query("UPDATE day_logs SET waterMl = MAX(0, waterMl + :delta) WHERE id = :id")
    suspend fun addWater(id: Long, delta: Int)

    @Query("UPDATE day_logs SET note = :note WHERE id = :id")
    suspend fun setNote(id: Long, note: String)

    @Query(
        "UPDATE day_logs SET targetKcal = :kcal, targetProtein = :protein, targetCarbs = :carbs, " +
            "targetFat = :fat, targetFiber = :fiber WHERE id = :id"
    )
    suspend fun updateTargets(id: Long, kcal: Int, protein: Int, carbs: Int, fat: Int, fiber: Int)

    @Query(
        "SELECT d.dateString AS dateString, d.targetKcal AS targetKcal, d.targetProtein AS targetProtein, " +
            "d.waterMl AS waterMl, d.note AS note, " +
            "COALESCE(SUM(e.calories * e.multiplier), 0) AS kcal, " +
            "COALESCE(SUM(e.protein * e.multiplier), 0) AS protein, " +
            "COALESCE(SUM(e.carbs * e.multiplier), 0) AS carbs, " +
            "COALESCE(SUM(e.fat * e.multiplier), 0) AS fat, " +
            "COALESCE(SUM(e.fiber * e.multiplier), 0) AS fiber " +
            "FROM day_logs d LEFT JOIN food_entries e ON e.dayLogId = d.id " +
            "WHERE d.dateString BETWEEN :fromDate AND :toDate " +
            "GROUP BY d.id ORDER BY d.dateString ASC"
    )
    fun observeSummaries(fromDate: String, toDate: String): Flow<List<DaySummary>>
}

@Dao
interface FoodEntryDao {
    /** REPLACE lets an undo put a deleted entry back with its original id. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: FoodEntry): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<FoodEntry>): List<Long>

    @Update
    suspend fun update(entry: FoodEntry)

    @Delete
    suspend fun delete(entry: FoodEntry)

    @Query("SELECT * FROM food_entries WHERE id = :id")
    suspend fun getById(id: Long): FoodEntry?

    @Query("SELECT * FROM food_entries WHERE dayLogId = :dayLogId ORDER BY timestamp ASC, id ASC")
    fun observeForDay(dayLogId: Long): Flow<List<FoodEntry>>

    @Query("SELECT * FROM food_entries WHERE dayLogId = :dayLogId ORDER BY timestamp ASC, id ASC")
    suspend fun getForDay(dayLogId: Long): List<FoodEntry>

    @Query("SELECT * FROM food_entries ORDER BY timestamp ASC, id ASC")
    suspend fun getAll(): List<FoodEntry>

    @Query("DELETE FROM food_entries")
    suspend fun deleteAll()

    @Query("UPDATE food_entries SET multiplier = :multiplier WHERE id = :id")
    suspend fun setMultiplier(id: Long, multiplier: Float)

    /** Favorites are per food name, so pinning "Dal tadka" pins every earlier log of it. */
    @Query("UPDATE food_entries SET isFavorite = :favorite WHERE name = :name")
    suspend fun setFavoriteByName(name: String, favorite: Boolean)

    @Query("SELECT * FROM food_entries WHERE isFavorite = 1 GROUP BY name ORDER BY MAX(timestamp) DESC")
    fun observeFavorites(): Flow<List<FoodEntry>>

    @Query("SELECT * FROM food_entries GROUP BY name ORDER BY MAX(timestamp) DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<FoodEntry>>

    @Query(
        "SELECT COALESCE(SUM(calories * multiplier), 0) AS kcal, " +
            "COALESCE(SUM(protein * multiplier), 0) AS protein, " +
            "COALESCE(SUM(carbs * multiplier), 0) AS carbs, " +
            "COALESCE(SUM(fat * multiplier), 0) AS fat, " +
            "COALESCE(SUM(fiber * multiplier), 0) AS fiber " +
            "FROM food_entries WHERE dayLogId = :dayLogId"
    )
    fun observeTotalsForDay(dayLogId: Long): Flow<DayTotals>

    @Query(
        "SELECT COALESCE(SUM(calories * multiplier), 0) AS kcal, " +
            "COALESCE(SUM(protein * multiplier), 0) AS protein, " +
            "COALESCE(SUM(carbs * multiplier), 0) AS carbs, " +
            "COALESCE(SUM(fat * multiplier), 0) AS fat, " +
            "COALESCE(SUM(fiber * multiplier), 0) AS fiber " +
            "FROM food_entries WHERE dayLogId = :dayLogId"
    )
    suspend fun totalsForDay(dayLogId: Long): DayTotals
}

@Dao
interface FoodCacheDao {
    @Query("SELECT * FROM food_cache WHERE normalizedKey = :key LIMIT 1")
    suspend fun findByKey(key: String): FoodCache?

    /** REPLACE on the unique key refreshes an existing estimate. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(cache: FoodCache): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<FoodCache>): List<Long>

    @Query("UPDATE food_cache SET hitCount = hitCount + 1 WHERE id = :id")
    suspend fun bumpHitCount(id: Long)

    @Query("SELECT COUNT(*) FROM food_cache")
    suspend fun count(): Int

    @Query("SELECT * FROM food_cache ORDER BY id ASC")
    suspend fun getAll(): List<FoodCache>

    @Query("DELETE FROM food_cache")
    suspend fun deleteAll()
}

@Dao
interface WeightLogDao {
    /** One weight per date: REPLACE on the unique date overwrites it. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(log: WeightLog): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(logs: List<WeightLog>): List<Long>

    @Query("SELECT * FROM weight_logs ORDER BY dateString DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<WeightLog>>

    @Query("SELECT * FROM weight_logs ORDER BY dateString ASC")
    suspend fun getAll(): List<WeightLog>

    @Query("DELETE FROM weight_logs WHERE dateString = :dateString")
    suspend fun deleteByDate(dateString: String)

    @Query("DELETE FROM weight_logs")
    suspend fun deleteAll()
}

@Dao
interface SavedMealDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(meal: SavedMeal): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(meals: List<SavedMeal>): List<Long>

    @Delete
    suspend fun delete(meal: SavedMeal)

    @Query("SELECT * FROM saved_meals ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<SavedMeal>>

    @Query("SELECT * FROM saved_meals ORDER BY id ASC")
    suspend fun getAll(): List<SavedMeal>

    @Query("DELETE FROM saved_meals")
    suspend fun deleteAll()
}

@Dao
interface PendingEntryDao {
    @Insert
    suspend fun insert(entry: PendingEntry): Long

    @Update
    suspend fun update(entry: PendingEntry)

    @Delete
    suspend fun delete(entry: PendingEntry)

    @Query("SELECT * FROM pending_entries WHERE status = 'pending' ORDER BY timestamp ASC, id ASC")
    suspend fun getPending(): List<PendingEntry>

    @Query("SELECT COUNT(*) FROM pending_entries WHERE status = 'pending'")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface FoodSeedDao {
    @Query("SELECT COUNT(*) FROM food_seeds")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(seeds: List<FoodSeed>): List<Long>

    @Query("DELETE FROM food_seeds")
    suspend fun deleteAll()

    @Query("SELECT * FROM food_seeds WHERE searchKeys LIKE '%|' || :key || '|%' ORDER BY id ASC LIMIT 1")
    suspend fun findByKey(key: String): FoodSeed?

    @Query("SELECT * FROM food_seeds WHERE searchKeys LIKE '%' || :fragment || '%' ORDER BY name ASC LIMIT :limit")
    suspend fun search(fragment: String, limit: Int): List<FoodSeed>
}
