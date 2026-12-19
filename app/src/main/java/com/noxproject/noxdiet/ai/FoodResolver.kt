package com.noxproject.noxdiet.ai

import com.noxproject.noxdiet.core.ParsedQuery
import com.noxproject.noxdiet.core.QueryNormalizer
import com.noxproject.noxdiet.data.db.Confidence
import com.noxproject.noxdiet.data.db.EntrySource
import com.noxproject.noxdiet.data.db.FoodEntry
import com.noxproject.noxdiet.data.db.FoodSeed
import com.noxproject.noxdiet.data.prefs.CookingStyle
import com.noxproject.noxdiet.data.repo.FoodLookup
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

/** The outcome for one food phrase. Drafts still need a day and timestamp (DietRepository.addEntry). */
sealed interface SegmentResult {
    val text: String

    data class Found(
        override val text: String,
        val drafts: List<FoodEntry>,
        val source: String,
        val provider: String?
    ) : SegmentResult

    /** No connection or providers busy: the phrase was saved in the offline queue for later. */
    data class Queued(override val text: String) : SegmentResult

    data class Failed(override val text: String, val reason: ResolveFailure) : SegmentResult
}

enum class ResolveFailure { UNREADABLE, NO_PROVIDER, ALL_FAILED }

/**
 * Resolves what the user typed or said into food entries.
 * Order for every phrase: cache, bundled seed foods, AI fallback chain, offline queue.
 *
 * Nutrient values on a draft are for one portion (or 100 g / 100 ml when the user gave a weight),
 * and the amount eaten is the draft's multiplier.
 */
class FoodResolver(
    private val library: FoodLookup,
    private val fallback: FallbackManager,
    private val cookingStyle: suspend () -> CookingStyle,
    private val enqueue: suspend (String) -> Unit
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun resolve(input: String): List<SegmentResult> =
        split(input).map { resolveSegment(it) }

    /** [queueOnTemporary] is false when the offline queue itself is retrying, so it never duplicates a phrase. */
    suspend fun resolveSegment(text: String, queueOnTemporary: Boolean = true): SegmentResult {
        val parsed = QueryNormalizer.parse(text)
        if (parsed.foodName.isBlank()) return SegmentResult.Failed(text, ResolveFailure.UNREADABLE)
        val multiplier = multiplierFor(parsed)

        library.findCached(text)?.let { cached ->
            val items = decode(cached.resolvedJson)
            if (items != null) {
                return SegmentResult.Found(
                    text, drafts(items, text, multiplier, EntrySource.CACHE, cached.provider), EntrySource.CACHE, cached.provider
                )
            }
        }

        library.findSeed(text)?.let { seed ->
            seedDraft(seed, parsed, text)?.let { draft ->
                return SegmentResult.Found(text, listOf(draft), EntrySource.SEED, null)
            }
        }

        val system = AiPrompts.foodSystem(cookingStyle())
        val user = AiPrompts.foodUser(parsed.foodName, parsed.unit)
        return when (val outcome = fallback.run(system, user, parse = FoodJsonParser::parse)) {
            is AiOutcome.Success -> {
                val providerId = outcome.provider.id
                library.saveToCache(text, json.encodeToString(AiFoodResponse.serializer(), AiFoodResponse(outcome.value)), providerId)
                SegmentResult.Found(
                    text, drafts(outcome.value, text, multiplier, EntrySource.AI, providerId), EntrySource.AI, providerId
                )
            }
            is AiOutcome.Failure -> when (outcome.reason) {
                FailureReason.NO_PROVIDER -> SegmentResult.Failed(text, ResolveFailure.NO_PROVIDER)
                FailureReason.TEMPORARY -> {
                    if (queueOnTemporary) enqueue(text)
                    SegmentResult.Queued(text)
                }
                FailureReason.REJECTED -> SegmentResult.Failed(text, ResolveFailure.ALL_FAILED)
            }
        }
    }

    private fun decode(raw: String): List<ParsedFood>? = try {
        json.decodeFromString(AiFoodResponse.serializer(), raw).items.takeIf { it.isNotEmpty() }
    } catch (e: Exception) {
        null
    }

    private fun isWeight(unit: String?) = unit == "g" || unit == "ml"

    /** Weights are priced per 100, so 150 g is 1.5. Everything else counts portions. */
    private fun multiplierFor(parsed: ParsedQuery): Float =
        (if (isWeight(parsed.unit)) parsed.quantity / 100.0 else parsed.quantity).toFloat()

    private fun drafts(
        items: List<ParsedFood>, text: String, multiplier: Float, source: String, provider: String?
    ): List<FoodEntry> = items.map { f ->
        FoodEntry(
            timestamp = 0L, dayLogId = 0L, rawInput = text, name = f.name, portion = f.portion,
            calories = f.calories, protein = f.protein, carbs = f.carbs, fat = f.fat, fiber = f.fiber,
            iron = f.iron, calcium = f.calcium, sodium = f.sodium, sugar = f.sugar, vitB12 = f.vitB12, vitD = f.vitD,
            multiplier = multiplier, source = source, confidence = f.confidence, provider = provider
        )
    }

    /**
     * Uses a bundled food only when its serving matches what the user said: a weight, or the same
     * unit, or no unit at all for a one-piece serving. Anything else goes to the AI.
     */
    private fun seedDraft(seed: FoodSeed, parsed: ParsedQuery, text: String): FoodEntry? {
        val per100 = isWeight(parsed.unit)
        if (!per100) {
            val tokens = parsed.key.split(' ').filter { it.isNotEmpty() }
            val core = parsed.coreKey.split(' ').filter { it.isNotEmpty() }
            val extra = tokens.size - core.size - (if (parsed.unit != null) 1 else 0)
            if (extra > 0) return null // a size word such as "large" changes the portion
            val label = seed.portionLabel.lowercase()
            val count = Regex("^(\\d+)").find(label)?.value?.toIntOrNull() ?: 1
            if (count != 1) return null
            val unit = parsed.unit
            if (unit != null && !unitMatches(unit, label)) return null
        }
        val grams = if (per100) 100f else seed.portionGrams
        fun scale(v: Float) = v * grams / 100f
        fun r1(v: Float) = (v * 10).roundToInt() / 10f
        fun r2(v: Float) = (v * 100).roundToInt() / 100f
        return FoodEntry(
            timestamp = 0L, dayLogId = 0L, rawInput = text, name = seed.name,
            portion = if (per100) "100 ${parsed.unit}" else seed.portionLabel,
            calories = scale(seed.kcalPer100).roundToInt(),
            protein = r1(scale(seed.proteinPer100)), carbs = r1(scale(seed.carbsPer100)),
            fat = r1(scale(seed.fatPer100)), fiber = r1(scale(seed.fiberPer100)),
            iron = r2(scale(seed.ironPer100)), calcium = r1(scale(seed.calciumPer100)),
            sodium = r1(scale(seed.sodiumPer100)), sugar = r1(scale(seed.sugarPer100)),
            vitB12 = r2(scale(seed.b12Per100)), vitD = r2(scale(seed.vitDPer100)),
            multiplier = multiplierFor(parsed), source = EntrySource.SEED, confidence = Confidence.HIGH
        )
    }

    private fun unitMatches(unit: String, label: String) =
        label.contains(unit) || (unit == "katori" && label.contains("bowl"))

    companion object {
        private val splitter = Regex("[,;+\\n]|\\s&\\s|\\s(?:aur|and)\\s|\\s\u0914\u0930\\s", RegexOption.IGNORE_CASE)

        /** Splits "2 roti aur 1 katori dal, chai" into separate food phrases. */
        fun split(input: String): List<String> =
            input.split(splitter).map { it.trim() }.filter { it.isNotEmpty() }
    }
}
