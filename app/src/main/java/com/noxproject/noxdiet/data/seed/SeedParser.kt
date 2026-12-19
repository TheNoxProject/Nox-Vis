package com.noxproject.noxdiet.data.seed

import com.noxproject.noxdiet.core.QueryNormalizer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** One food from assets/seed_foods.json. All nutrient values are per 100 g and approximate. */
@Serializable
data class SeedJson(
    val names: List<String>,
    val portion: String,
    val grams: Float,
    val kcal: Float,
    val protein: Float,
    val carbs: Float,
    val fat: Float,
    val fiber: Float,
    val iron: Float = 0f,
    val calcium: Float = 0f,
    val sodium: Float = 0f,
    val sugar: Float = 0f,
    val b12: Float = 0f,
    val d: Float = 0f
)

/** Pure parsing helpers for the bundled seed foods. */
object SeedParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): List<SeedJson> = json.decodeFromString(ListSerializer(SeedJson.serializer()), text)

    /** Normalized food keys for each name, matching what [QueryNormalizer] produces for a query. */
    fun coreKeys(names: List<String>): List<String> =
        names.map { QueryNormalizer.parse(it).coreKey }.filter { it.isNotEmpty() }.distinct()

    /** Pipe-delimited keys such as "|roti|chapati|", searched with LIKE '%|key|%'. */
    fun searchKeys(names: List<String>): String =
        coreKeys(names).joinToString(separator = "|", prefix = "|", postfix = "|")

    /** Display name: the first alias with its first letter capitalized. */
    fun displayName(names: List<String>): String =
        names.first().replaceFirstChar { it.uppercase() }
}
