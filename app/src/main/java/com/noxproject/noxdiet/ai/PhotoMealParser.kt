package com.noxproject.noxdiet.ai

import com.noxproject.noxdiet.data.db.Confidence
import com.noxproject.noxdiet.data.db.EntrySource
import com.noxproject.noxdiet.data.db.FoodEntry

sealed interface PhotoResult {
    data class Found(val drafts: List<FoodEntry>, val provider: String) : PhotoResult
    /** [NO_PROVIDER] here also covers "no provider that can read pictures". */
    data class Failed(val reason: FailureReason) : PhotoResult
}

/**
 * Photo logging: a picture of a plate becomes draft entries the user reviews before saving.
 * Estimates from a photo are never "high" confidence, and photos are not cached or queued.
 */
class PhotoMealParser(
    private val fallback: FallbackManager,
    private val cookingStyle: suspend () -> com.noxproject.noxdiet.data.prefs.CookingStyle
) {
    suspend fun parse(image: AiImage, hint: String? = null): PhotoResult {
        val note = hint?.trim()?.takeIf { it.isNotEmpty() }?.let { "\nThe user says: $it" }.orEmpty()
        val user = "Identify the foods on this plate and estimate the portion actually shown.$note"
        return when (val out = fallback.run(system(), user, image = image, parse = FoodJsonParser::parse)) {
            is AiOutcome.Success -> PhotoResult.Found(
                out.value.map { f ->
                    FoodEntry(
                        timestamp = 0L, dayLogId = 0L, rawInput = hint?.trim().orEmpty().ifEmpty { f.name },
                        name = f.name, portion = f.portion, calories = f.calories, protein = f.protein,
                        carbs = f.carbs, fat = f.fat, fiber = f.fiber, iron = f.iron, calcium = f.calcium,
                        sodium = f.sodium, sugar = f.sugar, multiplier = 1f, source = EntrySource.AI,
                        confidence = if (f.confidence == Confidence.HIGH) Confidence.MEDIUM else f.confidence,
                        provider = out.provider.id
                    )
                },
                out.provider.id
            )
            is AiOutcome.Failure -> PhotoResult.Failed(out.reason)
        }
    }

    private suspend fun system(): String = PHOTO_SYSTEM_PREFIX + "\n" + AiPrompts.foodSystem(cookingStyle())

    companion object {
        const val PHOTO_SYSTEM_PREFIX =
            "You are looking at a photo of a meal. Return one item per distinct food you can see. " +
                "For each item, the values must be for the amount actually on the plate, not for one standard serving, " +
                "and \"portion\" must describe that amount, for example \"2 rotis\" or \"about 1 katori\". " +
                "Where this conflicts with the rules below about one portion, follow this paragraph."
    }
}
