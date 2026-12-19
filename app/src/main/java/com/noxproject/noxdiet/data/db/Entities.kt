package com.noxproject.noxdiet.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** Where a logged entry's numbers came from. */
object EntrySource {
    const val AI = "ai"
    const val CACHE = "cache"
    const val SEED = "seed"
    const val MANUAL = "manual"
    const val PENDING = "pending"
}

/** How sure the estimate is. */
object Confidence {
    const val HIGH = "high"
    const val MEDIUM = "medium"
    const val LOW = "low"
}

/** One logical day. Targets are copied in when the day is created so history keeps the targets of that time. */
@Serializable
@Entity(tableName = "day_logs", indices = [Index(value = ["dateString"], unique = true)])
data class DayLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** ISO date (yyyy-MM-dd) of the logical day, see DayClock. */
    val dateString: String,
    val targetKcal: Int,
    val targetProtein: Int,
    val targetCarbs: Int,
    val targetFat: Int,
    val targetFiber: Int = 25,
    val note: String = "",
    val waterMl: Int = 0
)

/**
 * One logged food. The nutrient columns hold the values at multiplier 1.0; the amount actually
 * eaten is the value times [multiplier] (see the effective* helpers below).
 */
@Serializable
@Entity(
    tableName = "food_entries",
    foreignKeys = [
        ForeignKey(
            entity = DayLog::class,
            parentColumns = ["id"],
            childColumns = ["dayLogId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("dayLogId"), Index("timestamp"), Index("name")]
)
data class FoodEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val dayLogId: Long,
    val rawInput: String,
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
    /** Vitamin B12 in micrograms and vitamin D in micrograms. 0 means the source did not have a value. */
    val vitB12: Float = 0f,
    val vitD: Float = 0f,
    /** Optional meal category (breakfast, lunch...). Null when meal categories are switched off. */
    val category: String? = null,
    val isFavorite: Boolean = false,
    val multiplier: Float = 1f,
    val source: String = EntrySource.MANUAL,
    val confidence: String = Confidence.MEDIUM,
    /** Provider id that produced the estimate, or null for cache, seed and manual entries. */
    val provider: String? = null
)

fun FoodEntry.effectiveCalories(): Int = (calories * multiplier).roundToInt()
fun FoodEntry.effectiveProtein(): Float = protein * multiplier
fun FoodEntry.effectiveCarbs(): Float = carbs * multiplier
fun FoodEntry.effectiveFat(): Float = fat * multiplier
fun FoodEntry.effectiveFiber(): Float = fiber * multiplier

/**
 * Self-learning cache of AI estimates. [normalizedKey] comes from QueryNormalizer and is unique.
 * [resolvedJson] holds the per-single-unit estimate in the AI response format (written in Phase 3).
 */
@Serializable
@Entity(tableName = "food_cache", indices = [Index(value = ["normalizedKey"], unique = true)])
data class FoodCache(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val originalQuery: String,
    val normalizedKey: String,
    val resolvedJson: String,
    val provider: String? = null,
    val hitCount: Int = 0,
    val createdAt: Long
)

@Serializable
@Entity(tableName = "weight_logs", indices = [Index(value = ["dateString"], unique = true)])
data class WeightLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateString: String,
    val weightKg: Float
)

/** A named group of foods the user logs together, such as "my usual dal chawal". */
@Serializable
@Entity(tableName = "saved_meals")
data class SavedMeal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** JSON list of MealItem. */
    val itemsJson: String,
    val createdAt: Long
)

/** A phrase typed or spoken while offline, waiting to be resolved by the AI. */
@Entity(tableName = "pending_entries")
data class PendingEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val rawInput: String,
    val timestamp: Long,
    val status: String = STATUS_PENDING,
    val attempts: Int = 0
) {
    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_FAILED = "failed"
    }
}

/**
 * A bundled Indian food. Values are per 100 g and approximate. [portionLabel] and [portionGrams]
 * describe one common serving; use them only when the user's unit matches that serving, otherwise
 * ask the AI. [searchKeys] is pipe delimited, for example "|roti|chapati|phulka|".
 */
@Entity(tableName = "food_seeds", indices = [Index("name")])
data class FoodSeed(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val searchKeys: String,
    val portionLabel: String,
    val portionGrams: Float,
    val kcalPer100: Float,
    val proteinPer100: Float,
    val carbsPer100: Float,
    val fatPer100: Float,
    val fiberPer100: Float,
    /** Micronutrients per 100 g. 0 means the source did not have a value. */
    val ironPer100: Float = 0f,
    val calciumPer100: Float = 0f,
    val sodiumPer100: Float = 0f,
    val sugarPer100: Float = 0f,
    val b12Per100: Float = 0f,
    val vitDPer100: Float = 0f
)
