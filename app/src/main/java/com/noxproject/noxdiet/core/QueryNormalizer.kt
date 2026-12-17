package com.noxproject.noxdiet.core

import java.util.Locale

/**
 * The result of normalizing one food phrase.
 *
 * @property key identity of the phrase including its unit and size words, e.g. "dal katori tadka".
 *   Used as the cache key, because the cached values are per this exact unit.
 * @property coreKey only the words that identify the food, e.g. "dal tadka". Used for seed lookup.
 * @property quantity how many units, e.g. 2.0 for "do roti". Defaults to 1.0.
 * @property unit canonical unit word if one was found ("katori", "glass", "mutthi", "g" and so on).
 * @property foodName the food words in the order the user wrote them.
 */
data class ParsedQuery(
    val key: String,
    val coreKey: String,
    val quantity: Double,
    val unit: String?,
    val foodName: String
)

/**
 * Turns messy Hinglish or English phrases into stable keys, so "2 roti", "do roti" and "2roti"
 * all resolve to the same cached entry. It handles one food item; the AI layer splits
 * multi-item sentences before calling this.
 */
object QueryNormalizer {

    private val devanagariDigits = mapOf(
        '\u0966' to '0', '\u0967' to '1', '\u0968' to '2', '\u0969' to '3', '\u096A' to '4',
        '\u096B' to '5', '\u096C' to '6', '\u096D' to '7', '\u096E' to '8', '\u096F' to '9'
    )

    /** Number words in English, romanized Hindi and Devanagari. "thoda" (a little) counts as half. */
    private val numberWords: Map<String, Double> = mapOf(
        "ek" to 1.0, "one" to 1.0, "\u090F\u0915" to 1.0,
        "do" to 2.0, "two" to 2.0, "\u0926\u094B" to 2.0,
        "teen" to 3.0, "three" to 3.0, "\u0924\u0940\u0928" to 3.0,
        "char" to 4.0, "chaar" to 4.0, "four" to 4.0, "\u091A\u093E\u0930" to 4.0,
        "paanch" to 5.0, "panch" to 5.0, "five" to 5.0, "\u092A\u093E\u0902\u091A" to 5.0, "\u092A\u093E\u0901\u091A" to 5.0,
        "chhe" to 6.0, "six" to 6.0, "\u091B\u0939" to 6.0,
        "saat" to 7.0, "seven" to 7.0, "\u0938\u093E\u0924" to 7.0,
        "aath" to 8.0, "eight" to 8.0, "\u0906\u0920" to 8.0,
        "nau" to 9.0, "nine" to 9.0, "\u0928\u094C" to 9.0,
        "das" to 10.0, "ten" to 10.0, "\u0926\u0938" to 10.0,
        "aadha" to 0.5, "aadhi" to 0.5, "adha" to 0.5, "adhi" to 0.5, "half" to 0.5,
        "\u0906\u0927\u093E" to 0.5, "\u0906\u0927\u0940" to 0.5,
        "quarter" to 0.25,
        "dedh" to 1.5, "derh" to 1.5, "\u0921\u0947\u0922\u093C" to 1.5, "\u0921\u0947\u0922" to 1.5,
        "dhai" to 2.5, "dhaai" to 2.5, "\u0922\u093E\u0908" to 2.5,
        "thoda" to 0.5, "thodi" to 0.5, "\u0925\u094B\u0921\u093C\u093E" to 0.5, "\u0925\u094B\u0921\u093C\u0940" to 0.5
    )

    private val fillers = setOf(
        "sa", "si", "se", "ke", "ka", "ki", "of", "a", "an", "the", "some", "with", "aur", "and", "plus",
        "\u0938\u093E", "\u0938\u0940"
    )

    /** Spoken variants mapped to one canonical unit word. */
    private val unitSynonyms = mapOf(
        "katori" to "katori", "katoris" to "katori", "katora" to "katori", "bowl" to "katori", "bowls" to "katori",
        "cup" to "cup", "cups" to "cup",
        "glass" to "glass", "glasses" to "glass", "gilas" to "glass", "gilaas" to "glass",
        "plate" to "plate", "plates" to "plate",
        "piece" to "piece", "pieces" to "piece", "pc" to "piece", "pcs" to "piece",
        "slice" to "slice", "slices" to "slice",
        "tsp" to "tsp", "teaspoon" to "tsp", "teaspoons" to "tsp",
        "tbsp" to "tbsp", "tablespoon" to "tbsp", "tablespoons" to "tbsp",
        "chamach" to "chamach", "chammach" to "chamach",
        "mutthi" to "mutthi", "muthi" to "mutthi", "mushti" to "mutthi", "handful" to "mutthi",
        "scoop" to "scoop", "scoops" to "scoop",
        "packet" to "packet", "pack" to "packet", "packets" to "packet",
        "can" to "can",
        "g" to "g", "gm" to "g", "gms" to "g", "gram" to "g", "grams" to "g",
        "ml" to "ml"
    )

    private val units: Set<String> = unitSynonyms.values.toSet()

    private val sizes = setOf(
        "small", "medium", "large", "big", "regular",
        "chhota", "chota", "chhoti", "choti", "bada", "badi"
    )

    private val boundary = Regex("(?<=\\d)(?=[a-z])|(?<=[a-z])(?=\\d)")
    private val punctuation = Regex("[^\\p{L}\\p{M}\\p{N}./ ]")
    private val whitespace = Regex("\\s+")
    private val fraction = Regex("^(\\d+)/(\\d+)$")

    fun parse(raw: String): ParsedQuery {
        val lowered = raw.lowercase(Locale.ROOT)
        val asciiDigits = buildString(lowered.length) { lowered.forEach { append(devanagariDigits[it] ?: it) } }
        val cleaned = asciiDigits.replace(boundary, " ").replace(punctuation, " ")
        val tokens = cleaned.split(whitespace).map { it.trim('.', '/') }.filter { it.isNotEmpty() }

        var quantity: Double? = null
        var unit: String? = null
        val keyTokens = mutableListOf<String>()
        val foodTokens = mutableListOf<String>()

        for (token in tokens) {
            if (token in fillers) continue
            if (quantity == null) {
                val q = quantityOf(token)
                if (q != null) {
                    quantity = q
                    continue
                }
            }
            val word = canonical(token)
            when {
                word in units -> {
                    if (unit == null) unit = word
                    keyTokens += word
                }
                word in sizes -> keyTokens += word
                else -> {
                    keyTokens += word
                    foodTokens += word
                }
            }
        }

        return ParsedQuery(
            key = keyTokens.sorted().joinToString(" "),
            coreKey = foodTokens.sorted().joinToString(" "),
            quantity = quantity ?: 1.0,
            unit = unit,
            foodName = foodTokens.joinToString(" ")
        )
    }

    private fun quantityOf(token: String): Double? {
        token.toDoubleOrNull()?.takeIf { it > 0 }?.let { return it }
        fraction.matchEntire(token)?.let { match ->
            val top = match.groupValues[1].toDouble()
            val bottom = match.groupValues[2].toDouble()
            if (top > 0 && bottom > 0) return top / bottom
        }
        return numberWords[token]
    }

    /** Maps unit spellings to one form and strips a simple plural "s" from other words. */
    private fun canonical(token: String): String {
        unitSynonyms[token]?.let { return it }
        val singular = if (token.length > 3 && token.endsWith("s") && !token.endsWith("ss") && !token.endsWith("us")) {
            token.dropLast(1)
        } else {
            token
        }
        return unitSynonyms[singular] ?: singular
    }
}
