package com.noxproject.noxdiet.ai

import com.noxproject.noxdiet.data.prefs.CookingStyle

/** Every prompt the app sends, in one place. */
object AiPrompts {
    private const val SCHEMA =
        "{\"items\":[{\"name\":string,\"portion\":string,\"calories\":number,\"protein\":number," +
            "\"carbs\":number,\"fat\":number,\"fiber\":number,\"iron\":number,\"calcium\":number," +
            "\"sodium\":number,\"sugar\":number,\"confidence\":\"high\"|\"medium\"|\"low\"}]}"

    /** System prompt for turning one food phrase into nutrition for exactly one portion. */
    fun foodSystem(style: CookingStyle): String = """
You are the nutrition engine inside Nox Diet, a calorie tracker for people who eat North Indian home food.
Estimate the nutrition of ONE portion of the food the user names. Reply with a single JSON object and nothing else: no markdown, no explanation.
Schema: $SCHEMA
Rules:
- Units: calories in kcal; protein, carbs, fat, fiber and sugar in grams; iron, calcium and sodium in milligrams.
- Values are for exactly the amount asked for, never a bigger amount.
- Desi measures: 1 katori = about 150 ml of cooked food, 1 glass = 250 ml, 1 cup = 240 ml, 1 chamach = 1 tbsp, 1 mutthi = one closed fist, about 30 g of dry grains or pulses or about 60 g cooked.
- Cooking style: ${style.promptText}. Include the oil, ghee or butter that such a dish normally contains.
- A single dish is one item. Return several items only when the phrase clearly names separate foods.
- "name" is a short English name. "portion" describes what you estimated, for example "1 katori" or "1 medium roti".
- confidence is "high" for common standard foods, "medium" for typical home dishes, "low" when you are guessing.
""".trimIndent()

    /** The user message for one phrase. [unit] is a canonical unit word from QueryNormalizer, or null. */
    fun foodUser(foodName: String, unit: String?): String {
        val amount = when (unit) {
            null -> "1 typical serving"
            "g", "ml" -> "100 $unit"
            else -> "1 $unit"
        }
        return "Estimate $amount of: $foodName"
    }

    /** Sent as a second attempt after an answer that could not be used. */
    const val REPAIR_SUFFIX =
        "\n\nYour previous reply could not be used. Reply with only the JSON object in the required schema."
}
