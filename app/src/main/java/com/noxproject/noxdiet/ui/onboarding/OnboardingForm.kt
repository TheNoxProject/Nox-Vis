package com.noxproject.noxdiet.ui.onboarding

import com.noxproject.noxdiet.data.prefs.ActivityLevel
import com.noxproject.noxdiet.data.prefs.CookingStyle
import com.noxproject.noxdiet.data.prefs.Goal
import com.noxproject.noxdiet.data.prefs.Sex
import com.noxproject.noxdiet.data.prefs.UserProfile

/** The profile as typed, before it is checked. Numbers stay text so half-typed values are fine. */
data class OnboardingForm(
    val name: String = "",
    val age: String = "",
    val sex: Sex = Sex.OTHER,
    val heightCm: String = "",
    val weightKg: String = "",
    val goal: Goal = Goal.MAINTAIN,
    val activity: ActivityLevel = ActivityLevel.LIGHT,
    val cooking: CookingStyle = CookingStyle.NORMAL
) {
    /** A short message about the first problem, or null if the profile is usable. */
    fun profileError(): String? {
        val a = age.trim().toIntOrNull()
        val h = heightCm.trim().toFloatOrNull()
        val w = weightKg.trim().toFloatOrNull()
        return when {
            a == null || a !in 10..100 -> "Enter an age between 10 and 100."
            h == null || h !in 100f..250f -> "Enter your height in cm (100 to 250)."
            w == null || w !in 25f..300f -> "Enter your weight in kg (25 to 300)."
            else -> null
        }
    }

    /** The checked profile, or null while [profileError] is not null. */
    fun toProfile(): UserProfile? {
        if (profileError() != null) return null
        return UserProfile(
            name = name.trim().take(40),
            age = age.trim().toInt(),
            sex = sex,
            weightKg = weightKg.trim().toFloat(),
            heightCm = heightCm.trim().toFloat(),
            goal = goal,
            activity = activity,
            cookingStyle = cooking
        )
    }
}

/** Targets as typed on the targets step. Blank or invalid fields fall back to the calculated value. */
data class TargetFields(
    val kcal: String = "",
    val protein: String = "",
    val carbs: String = "",
    val fat: String = "",
    val fiber: String = ""
)
