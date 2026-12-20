package com.noxproject.noxdiet.data.prefs

import kotlinx.serialization.Serializable

/** The user's goal, which shifts the calorie target. */
enum class Goal { LOSS, GAIN, MAINTAIN }

/** Default cooking style, passed to the AI so oil and ghee are estimated sensibly. */
enum class CookingStyle(val promptText: String) {
    LOW_OIL("home cooked with very little oil"),
    NORMAL("normal home cooking"),
    RESTAURANT("restaurant style with generous oil, butter and cream")
}

/** Activity multiplier used with the basal metabolic rate. */
enum class ActivityLevel(val factor: Double) {
    SEDENTARY(1.2),
    LIGHT(1.375),
    MODERATE(1.55),
    ACTIVE(1.725)
}

/** Used only by the Mifflin-St Jeor formula. OTHER averages the two constants. */
enum class Sex { MALE, FEMALE, OTHER }

/** The AI providers the fallback chain can use. LOCAL is the user's own OpenAI-compatible endpoint. */
enum class ProviderType(
    val id: String,
    val displayName: String,
    val defaultModel: String,
    val baseUrl: String
) {
    GEMINI("gemini", "Gemini", "gemini-2.5-flash", "https://generativelanguage.googleapis.com/"),
    OPENAI("openai", "OpenAI", "gpt-4o-mini", "https://api.openai.com/"),
    CLAUDE("claude", "Claude", "claude-haiku-5-5", "https://api.anthropic.com/"),
    GROQ("groq", "Groq", "llama-3.3-70b-versatile", "https://api.groq.com/openai/"),
    MISTRAL("mistral", "Mistral", "mistral-small-latest", "https://api.mistral.ai/"),
    OPENROUTER("openrouter", "OpenRouter", "openrouter/auto", "https://openrouter.ai/api/"),
    LOCAL("local", "Local LLM", "", "");

    companion object {
        /** Cloud providers first, the Local LLM as the last resort. */
        val DEFAULT_ORDER: List<ProviderType> = listOf(GEMINI, OPENAI, CLAUDE, GROQ, MISTRAL, OPENROUTER, LOCAL)

        fun fromId(id: String): ProviderType? = entries.firstOrNull { it.id == id }
    }
}

@Serializable
data class UserProfile(
    val name: String = "",
    val age: Int = 25,
    val sex: Sex = Sex.OTHER,
    val weightKg: Float = 70f,
    val heightCm: Float = 170f,
    val goal: Goal = Goal.MAINTAIN,
    val activity: ActivityLevel = ActivityLevel.LIGHT,
    val cookingStyle: CookingStyle = CookingStyle.NORMAL
)

/** Manual overrides for the calculated daily targets. A null field means "use the calculated value". */
@Serializable
data class TargetOverrides(
    val kcal: Int? = null,
    val protein: Int? = null,
    val carbs: Int? = null,
    val fat: Int? = null,
    val fiber: Int? = null
)

/** Daily nutrition targets. */
data class Targets(
    val kcal: Int,
    val protein: Int,
    val carbs: Int,
    val fat: Int,
    val fiber: Int
)

/** Everything stored in the settings DataStore. API keys are NOT here; they live in SecureKeyStore. */
@Serializable
data class AppSettings(
    val profile: UserProfile = UserProfile(),
    val overrides: TargetOverrides = TargetOverrides(),
    /** Hour (0 to 11) at which a new logical day begins, so late-night logs stay on the current day. */
    val dayStartHour: Int = 4,
    val mealCategoriesEnabled: Boolean = false,
    val fallbackOrder: List<ProviderType> = ProviderType.DEFAULT_ORDER,
    val models: Map<ProviderType, String> = ProviderType.entries.associateWith { it.defaultModel },
    val localUrl: String = "",
    val onboardingDone: Boolean = false,
    val remindersEnabled: Boolean = false,
    val reminderTimes: List<String> = listOf("09:00", "13:30", "20:00"),
    val appLockEnabled: Boolean = false,
    val waterGoalMl: Int = 2500,
    /** Id of the chosen color theme (see NoxThemes). */
    val themeId: String = "midnight",
    /** Which metric fills the big ring on Home (a [HeroMetric] name). */
    val heroMetric: String = HeroMetric.CALORIES.name,
    /** True shows portions the desi way ("1 katori"); false shows grams. */
    val desiPortions: Boolean = true,
    val showWaterCard: Boolean = true,
    /** Version of the bundled seed foods already loaded into the database. */
    val seedVersion: Int = 0
)

/** The five numbers Home can show as its big ring. */
enum class HeroMetric(val label: String, val unit: String) {
    CALORIES("Calories", "kcal"),
    PROTEIN("Protein", "g"),
    CARBS("Carbs", "g"),
    FAT("Fat", "g"),
    FIBER("Fiber", "g");

    companion object {
        fun from(name: String?): HeroMetric = entries.firstOrNull { it.name == name } ?: CALORIES
    }
}
