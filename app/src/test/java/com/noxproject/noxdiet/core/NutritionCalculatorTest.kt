package com.noxproject.noxdiet.core

import com.noxproject.noxdiet.data.prefs.ActivityLevel
import com.noxproject.noxdiet.data.prefs.AppSettings
import com.noxproject.noxdiet.data.prefs.Goal
import com.noxproject.noxdiet.data.prefs.Sex
import com.noxproject.noxdiet.data.prefs.TargetOverrides
import com.noxproject.noxdiet.data.prefs.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NutritionCalculatorTest {
    private val man = UserProfile(
        age = 30, sex = Sex.MALE, weightKg = 80f, heightCm = 180f,
        goal = Goal.MAINTAIN, activity = ActivityLevel.MODERATE
    )

    @Test
    fun bmrMatchesMifflinStJeor() {
        assertEquals(1780.0, NutritionCalculator.bmr(man), 0.01)
    }

    @Test
    fun maintenanceTargets() {
        val t = NutritionCalculator.targets(man)
        assertEquals(2760, t.kcal)
        assertEquals(128, t.protein)
        assertEquals(83, t.fat)
        assertEquals(375, t.carbs)
        assertEquals(39, t.fiber)
    }

    @Test
    fun goalShiftsCalories() {
        assertEquals(2260, NutritionCalculator.targets(man.copy(goal = Goal.LOSS)).kcal)
        assertEquals(3060, NutritionCalculator.targets(man.copy(goal = Goal.GAIN)).kcal)
    }

    @Test
    fun targetNeverDropsBelowFloor() {
        val small = UserProfile(
            age = 25, sex = Sex.FEMALE, weightKg = 55f, heightCm = 160f,
            goal = Goal.LOSS, activity = ActivityLevel.SEDENTARY
        )
        val t = NutritionCalculator.targets(small)
        assertEquals(NutritionCalculator.MIN_KCAL, t.kcal)
        assertTrue(t.carbs >= 0)
    }

    @Test
    fun floorHelper() {
        assertTrue(NutritionCalculator.isBelowFloor(1100))
        assertFalse(NutritionCalculator.isBelowFloor(1200))
    }

    @Test
    fun overridesWinOverCalculatedValues() {
        val settings = AppSettings(profile = man, overrides = TargetOverrides(kcal = 2000, protein = 140))
        val t = settings.resolvedTargets()
        assertEquals(2000, t.kcal)
        assertEquals(140, t.protein)
        assertEquals(83, t.fat)
    }
}
