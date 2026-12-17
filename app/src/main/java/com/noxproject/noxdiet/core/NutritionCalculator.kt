package com.noxproject.noxdiet.core

import com.noxproject.noxdiet.data.prefs.AppSettings
import com.noxproject.noxdiet.data.prefs.Goal
import com.noxproject.noxdiet.data.prefs.Sex
import com.noxproject.noxdiet.data.prefs.Targets
import com.noxproject.noxdiet.data.prefs.UserProfile
import kotlin.math.roundToInt

/**
 * Calculates sensible default daily targets from the user's profile.
 * These are estimates, not medical advice. Every value can be overridden in Settings.
 */
object NutritionCalculator {
    /** Lowest calorie target the app will calculate. Settings shows a gentle warning below it. */
    const val MIN_KCAL = 1200

    private const val LOSS_DEFICIT = 500
    private const val GAIN_SURPLUS = 300
    private const val PROTEIN_G_PER_KG = 1.6
    private const val FAT_SHARE_OF_KCAL = 0.27
    private const val FIBER_G_PER_1000_KCAL = 14.0

    /** Mifflin-St Jeor basal metabolic rate in kcal per day. */
    fun bmr(profile: UserProfile): Double {
        val sexConstant = when (profile.sex) {
            Sex.MALE -> 5.0
            Sex.FEMALE -> -161.0
            Sex.OTHER -> -78.0
        }
        return 10.0 * profile.weightKg + 6.25 * profile.heightCm - 5.0 * profile.age + sexConstant
    }

    fun targets(profile: UserProfile): Targets {
        val maintenance = bmr(profile) * profile.activity.factor
        val adjusted = when (profile.goal) {
            Goal.LOSS -> maintenance - LOSS_DEFICIT
            Goal.GAIN -> maintenance + GAIN_SURPLUS
            Goal.MAINTAIN -> maintenance
        }
        val kcal = maxOf(MIN_KCAL, (adjusted / 10.0).roundToInt() * 10)
        val protein = (profile.weightKg * PROTEIN_G_PER_KG).roundToInt()
        val fat = (kcal * FAT_SHARE_OF_KCAL / 9.0).roundToInt()
        val carbs = ((kcal - protein * 4 - fat * 9) / 4.0).roundToInt().coerceAtLeast(0)
        val fiber = (kcal / 1000.0 * FIBER_G_PER_1000_KCAL).roundToInt()
        return Targets(kcal = kcal, protein = protein, carbs = carbs, fat = fat, fiber = fiber)
    }

    /** True if a target is below the floor, so Settings can warn the user. */
    fun isBelowFloor(kcal: Int): Boolean = kcal < MIN_KCAL
}

/** Calculated targets with the user's manual overrides applied on top. */
fun AppSettings.resolvedTargets(): Targets {
    val base = NutritionCalculator.targets(profile)
    return Targets(
        kcal = overrides.kcal ?: base.kcal,
        protein = overrides.protein ?: base.protein,
        carbs = overrides.carbs ?: base.carbs,
        fat = overrides.fat ?: base.fat,
        fiber = overrides.fiber ?: base.fiber
    )
}
