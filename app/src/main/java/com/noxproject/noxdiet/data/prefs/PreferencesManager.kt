package com.noxproject.noxdiet.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.noxDataStore: DataStore<Preferences> by preferencesDataStore(name = "nox_settings")

/**
 * Stores profile and app settings in a DataStore. API keys are deliberately not stored here;
 * they live in [SecureKeyStore] so they are encrypted.
 */
class PreferencesManager(context: Context) {
    private val store = context.applicationContext.noxDataStore

    val settings: Flow<AppSettings> = store.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { it.toSettings() }
        .distinctUntilChanged()

    suspend fun current(): AppSettings = settings.first()

    suspend fun updateProfile(profile: UserProfile) {
        store.edit { it.writeProfile(profile) }
    }

    suspend fun updateOverrides(overrides: TargetOverrides) {
        store.edit { it.writeOverrides(overrides) }
    }

    suspend fun setDayStartHour(hour: Int) {
        store.edit { it[Keys.DAY_START_HOUR] = hour.coerceIn(0, 11) }
    }

    suspend fun setMealCategoriesEnabled(enabled: Boolean) {
        store.edit { it[Keys.MEAL_CATEGORIES] = enabled }
    }

    suspend fun setFallbackOrder(order: List<ProviderType>) {
        store.edit { it[Keys.FALLBACK_ORDER] = order.distinct().joinToString(",") { p -> p.id } }
    }

    suspend fun setModel(provider: ProviderType, model: String) {
        store.edit { it[modelKey(provider)] = model.trim() }
    }

    suspend fun setLocalUrl(url: String) {
        store.edit { it[Keys.LOCAL_URL] = url.trim() }
    }

    suspend fun setOnboardingDone(done: Boolean) {
        store.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun setReminders(enabled: Boolean, times: List<String>) {
        store.edit {
            it[Keys.REMINDERS_ENABLED] = enabled
            it[Keys.REMINDER_TIMES] = times.joinToString(",")
        }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        store.edit { it[Keys.APP_LOCK] = enabled }
    }

    suspend fun setTheme(id: String) {
        store.edit { it[Keys.THEME] = id }
    }

    suspend fun setHeroMetric(name: String) {
        store.edit { it[Keys.HERO_METRIC] = name }
    }

    suspend fun setDesiPortions(on: Boolean) {
        store.edit { it[Keys.DESI_PORTIONS] = on }
    }

    suspend fun setShowWaterCard(on: Boolean) {
        store.edit { it[Keys.SHOW_WATER] = on }
    }

    suspend fun setWaterGoalMl(ml: Int) {
        store.edit { it[Keys.WATER_GOAL] = ml.coerceIn(500, 10000) }
    }

    /** The cached weekly AI insight as (week key, text), or null if none yet. */
    val insight: Flow<Pair<String, String>?> = store.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { p ->
            val week = p[Keys.INSIGHT_WEEK]
            val text = p[Keys.INSIGHT_TEXT]
            if (week != null && text != null) week to text else null
        }
        .distinctUntilChanged()

    suspend fun setInsight(weekKey: String, text: String) {
        store.edit {
            it[Keys.INSIGHT_WEEK] = weekKey
            it[Keys.INSIGHT_TEXT] = text
        }
    }

    suspend fun setSeedVersion(version: Int) {
        store.edit { it[Keys.SEED_VERSION] = version }
    }

    /** Applies settings from a backup. The bundled seed version is left as it is. */
    suspend fun restore(restored: AppSettings) {
        store.edit { prefs ->
            prefs.writeProfile(restored.profile)
            prefs.writeOverrides(restored.overrides)
            prefs[Keys.DAY_START_HOUR] = restored.dayStartHour.coerceIn(0, 11)
            prefs[Keys.MEAL_CATEGORIES] = restored.mealCategoriesEnabled
            prefs[Keys.FALLBACK_ORDER] = restored.fallbackOrder.distinct().joinToString(",") { it.id }
            restored.models.forEach { (provider, model) -> prefs[modelKey(provider)] = model }
            prefs[Keys.LOCAL_URL] = restored.localUrl
            prefs[Keys.ONBOARDING_DONE] = true
            prefs[Keys.REMINDERS_ENABLED] = restored.remindersEnabled
            prefs[Keys.REMINDER_TIMES] = restored.reminderTimes.joinToString(",")
            prefs[Keys.APP_LOCK] = restored.appLockEnabled
            prefs[Keys.WATER_GOAL] = restored.waterGoalMl.coerceIn(500, 10000)
            prefs[Keys.THEME] = restored.themeId
            prefs[Keys.HERO_METRIC] = restored.heroMetric
            prefs[Keys.DESI_PORTIONS] = restored.desiPortions
            prefs[Keys.SHOW_WATER] = restored.showWaterCard
        }
    }

    private object Keys {
        val NAME = stringPreferencesKey("profile_name")
        val AGE = intPreferencesKey("profile_age")
        val SEX = stringPreferencesKey("profile_sex")
        val WEIGHT = floatPreferencesKey("profile_weight_kg")
        val HEIGHT = floatPreferencesKey("profile_height_cm")
        val GOAL = stringPreferencesKey("profile_goal")
        val ACTIVITY = stringPreferencesKey("profile_activity")
        val COOKING = stringPreferencesKey("profile_cooking_style")

        val OVERRIDE_KCAL = intPreferencesKey("override_kcal")
        val OVERRIDE_PROTEIN = intPreferencesKey("override_protein")
        val OVERRIDE_CARBS = intPreferencesKey("override_carbs")
        val OVERRIDE_FAT = intPreferencesKey("override_fat")
        val OVERRIDE_FIBER = intPreferencesKey("override_fiber")

        val DAY_START_HOUR = intPreferencesKey("day_start_hour")
        val MEAL_CATEGORIES = booleanPreferencesKey("meal_categories")
        val FALLBACK_ORDER = stringPreferencesKey("fallback_order")
        val LOCAL_URL = stringPreferencesKey("local_url")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val REMINDER_TIMES = stringPreferencesKey("reminder_times")
        val APP_LOCK = booleanPreferencesKey("app_lock")
        val WATER_GOAL = intPreferencesKey("water_goal_ml")
        val THEME = stringPreferencesKey("theme_id")
        val HERO_METRIC = stringPreferencesKey("hero_metric")
        val DESI_PORTIONS = booleanPreferencesKey("desi_portions")
        val SHOW_WATER = booleanPreferencesKey("show_water_card")
        val SEED_VERSION = intPreferencesKey("seed_version")
        val INSIGHT_WEEK = stringPreferencesKey("insight_week")
        val INSIGHT_TEXT = stringPreferencesKey("insight_text")
    }

    private companion object {
        fun modelKey(provider: ProviderType): Preferences.Key<String> =
            stringPreferencesKey("model_${provider.id}")

        inline fun <reified T : Enum<T>> enumOr(raw: String?, fallback: T): T =
            raw?.let { value -> runCatching { enumValueOf<T>(value) }.getOrNull() } ?: fallback

        fun MutablePreferences.putOptional(key: Preferences.Key<Int>, value: Int?) {
            if (value == null) remove(key) else this[key] = value
        }

        fun MutablePreferences.writeProfile(p: UserProfile) {
            this[Keys.NAME] = p.name
            this[Keys.AGE] = p.age
            this[Keys.SEX] = p.sex.name
            this[Keys.WEIGHT] = p.weightKg
            this[Keys.HEIGHT] = p.heightCm
            this[Keys.GOAL] = p.goal.name
            this[Keys.ACTIVITY] = p.activity.name
            this[Keys.COOKING] = p.cookingStyle.name
        }

        fun MutablePreferences.writeOverrides(o: TargetOverrides) {
            putOptional(Keys.OVERRIDE_KCAL, o.kcal)
            putOptional(Keys.OVERRIDE_PROTEIN, o.protein)
            putOptional(Keys.OVERRIDE_CARBS, o.carbs)
            putOptional(Keys.OVERRIDE_FAT, o.fat)
            putOptional(Keys.OVERRIDE_FIBER, o.fiber)
        }

        fun Preferences.toSettings(): AppSettings {
            val defaults = AppSettings()
            val dp = defaults.profile
            val profile = UserProfile(
                name = this[Keys.NAME] ?: dp.name,
                age = this[Keys.AGE] ?: dp.age,
                sex = enumOr(this[Keys.SEX], dp.sex),
                weightKg = this[Keys.WEIGHT] ?: dp.weightKg,
                heightCm = this[Keys.HEIGHT] ?: dp.heightCm,
                goal = enumOr(this[Keys.GOAL], dp.goal),
                activity = enumOr(this[Keys.ACTIVITY], dp.activity),
                cookingStyle = enumOr(this[Keys.COOKING], dp.cookingStyle)
            )
            val overrides = TargetOverrides(
                kcal = this[Keys.OVERRIDE_KCAL],
                protein = this[Keys.OVERRIDE_PROTEIN],
                carbs = this[Keys.OVERRIDE_CARBS],
                fat = this[Keys.OVERRIDE_FAT],
                fiber = this[Keys.OVERRIDE_FIBER]
            )
            val storedOrder = this[Keys.FALLBACK_ORDER]
                ?.split(',')
                ?.mapNotNull { ProviderType.fromId(it.trim()) }
                ?.distinct()
                .orEmpty()
            // Keep the user's order, and append any provider they have not placed yet.
            val order = if (storedOrder.isEmpty()) {
                defaults.fallbackOrder
            } else {
                val missing = ProviderType.DEFAULT_ORDER.filter { it !in storedOrder }
                // New providers go in front of the Local LLM, which stays the last resort.
                val at = storedOrder.indexOf(ProviderType.LOCAL).let { if (it < 0) storedOrder.size else it }
                storedOrder.take(at) + missing.filter { it != ProviderType.LOCAL } + storedOrder.drop(at) +
                    missing.filter { it == ProviderType.LOCAL }
            }
            val models = ProviderType.entries.associateWith { provider ->
                this[modelKey(provider)] ?: provider.defaultModel
            }
            val reminderTimes = this[Keys.REMINDER_TIMES]
                ?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?: defaults.reminderTimes
            return AppSettings(
                profile = profile,
                overrides = overrides,
                dayStartHour = (this[Keys.DAY_START_HOUR] ?: defaults.dayStartHour).coerceIn(0, 11),
                mealCategoriesEnabled = this[Keys.MEAL_CATEGORIES] ?: defaults.mealCategoriesEnabled,
                fallbackOrder = order,
                models = models,
                localUrl = this[Keys.LOCAL_URL] ?: defaults.localUrl,
                onboardingDone = this[Keys.ONBOARDING_DONE] ?: defaults.onboardingDone,
                remindersEnabled = this[Keys.REMINDERS_ENABLED] ?: defaults.remindersEnabled,
                reminderTimes = reminderTimes,
                appLockEnabled = this[Keys.APP_LOCK] ?: defaults.appLockEnabled,
                waterGoalMl = this[Keys.WATER_GOAL] ?: defaults.waterGoalMl,
                themeId = this[Keys.THEME] ?: defaults.themeId,
                heroMetric = this[Keys.HERO_METRIC] ?: defaults.heroMetric,
                desiPortions = this[Keys.DESI_PORTIONS] ?: defaults.desiPortions,
                showWaterCard = this[Keys.SHOW_WATER] ?: defaults.showWaterCard,
                seedVersion = this[Keys.SEED_VERSION] ?: defaults.seedVersion
            )
        }
    }
}
