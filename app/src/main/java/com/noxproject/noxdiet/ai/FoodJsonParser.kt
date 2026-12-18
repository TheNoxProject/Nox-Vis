package com.noxproject.noxdiet.ai

import com.noxproject.noxdiet.data.db.Confidence
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Turns the raw text of an AI answer into validated foods. Models wrap JSON in markdown fences,
 * add chatter, quote numbers or return a bare array, so this is deliberately forgiving about
 * shape and strict about sense: impossible values are rejected so the fallback chain can retry.
 */
object FoodJsonParser {
    private const val MAX_ITEMS = 12
    private const val MAX_CALORIES = 6000
    private const val MAX_GRAMS = 1000f
    private val lenient = Json { isLenient = true; ignoreUnknownKeys = true }
    private val firstNumber = Regex("-?\\d+(?:\\.\\d+)?")

    fun parse(text: String): List<ParsedFood> {
        val element = extractJson(text)
        val rawItems: List<JsonElement> = when (element) {
            is JsonArray -> element
            is JsonObject -> {
                val list = (element["items"] ?: element["foods"]) as? JsonArray
                when {
                    list != null -> list
                    element.containsKey("name") -> listOf(element)
                    else -> bad("The answer has no food items.")
                }
            }
            else -> bad("The answer is not a JSON object.")
        }
        if (rawItems.isEmpty()) bad("The answer has no food items.")
        if (rawItems.size > MAX_ITEMS) bad("The answer has too many items.")
        return rawItems.map { item ->
            parseItem(item as? JsonObject ?: bad("A food item is not an object."))
        }
    }

    private fun parseItem(obj: JsonObject): ParsedFood {
        val name = obj.text("name")?.trim()?.take(80)
        if (name.isNullOrEmpty()) bad("A food item has no name.")
        val portion = obj.text("portion")?.trim()?.take(60)?.ifEmpty { null } ?: "1 serving"

        val protein = obj.number("protein")
        val carbs = obj.number("carbs")
        val fat = obj.number("fat")
        val fiber = obj.number("fiber") ?: 0.0
        var calories = obj.number("calories")
        if (calories == null) {
            if (protein == null && carbs == null && fat == null) bad("\"$name\" has no nutrition values.")
            calories = 4 * (protein ?: 0.0) + 4 * (carbs ?: 0.0) + 9 * (fat ?: 0.0)
        }

        val iron = obj.number("iron") ?: 0.0
        val calcium = obj.number("calcium") ?: 0.0
        val sodium = obj.number("sodium") ?: 0.0
        val sugar = obj.number("sugar") ?: 0.0

        val all = listOf(calories, protein ?: 0.0, carbs ?: 0.0, fat ?: 0.0, fiber, iron, calcium, sodium, sugar)
        if (all.any { it < 0 }) bad("\"$name\" has a negative value.")
        if (calories > MAX_CALORIES) bad("\"$name\" has an impossible calorie value.")
        if (listOf(protein ?: 0.0, carbs ?: 0.0, fat ?: 0.0, fiber, sugar).any { it > MAX_GRAMS }) {
            bad("\"$name\" has an impossible macro value.")
        }

        var confidence = when (obj.text("confidence")?.trim()?.lowercase()) {
            Confidence.HIGH -> Confidence.HIGH
            Confidence.LOW -> Confidence.LOW
            else -> Confidence.MEDIUM
        }
        // Calories that disagree badly with the macros are kept but flagged as shaky.
        val fromMacros = 4 * (protein ?: 0.0) + 4 * (carbs ?: 0.0) + 9 * (fat ?: 0.0)
        if (calories > 80 && fromMacros > 0 && abs(calories - fromMacros) / calories > 0.4) {
            confidence = Confidence.LOW
        }

        return ParsedFood(
            name = name,
            portion = portion,
            calories = calories.roundToInt(),
            protein = round1(protein ?: 0.0),
            carbs = round1(carbs ?: 0.0),
            fat = round1(fat ?: 0.0),
            fiber = round1(fiber),
            iron = round1(iron),
            calcium = round1(calcium),
            sodium = round1(sodium),
            sugar = round1(sugar),
            confidence = confidence
        )
    }

    internal fun extractJson(text: String): JsonElement {
        val body = text.trim().removePrefix("```json").removePrefix("```JSON").removePrefix("```").removeSuffix("```").trim()
        val objStart = body.indexOf('{')
        val arrStart = body.indexOf('[')
        val useArray = arrStart != -1 && (objStart == -1 || arrStart < objStart)
        val start = if (useArray) arrStart else objStart
        val end = if (useArray) body.lastIndexOf(']') else body.lastIndexOf('}')
        if (start == -1 || end <= start) bad("The answer contains no JSON.")
        return try {
            lenient.parseToJsonElement(body.substring(start, end + 1))
        } catch (e: Exception) {
            bad("The answer is not valid JSON.")
        }
    }

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    /** Reads a number that may arrive as 120, "120" or "about 120 kcal". Null when absent. */
    private fun JsonObject.number(key: String): Double? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        val content = primitive.contentOrNull ?: return null
        content.toDoubleOrNull()?.let { return it }
        return firstNumber.find(content)?.value?.toDoubleOrNull()
    }

    private fun round1(value: Double): Float = ((value * 10).roundToInt() / 10f)

    private fun bad(message: String): Nothing = throw AiException(AiErrorKind.BAD_RESPONSE, message)
}
