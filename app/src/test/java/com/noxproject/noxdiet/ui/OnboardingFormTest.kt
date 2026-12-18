package com.noxproject.noxdiet.ui

import com.noxproject.noxdiet.data.prefs.Goal
import com.noxproject.noxdiet.ui.onboarding.OnboardingForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OnboardingFormTest {
    private val valid = OnboardingForm(name = " Priyam ", age = "27", heightCm = "175", weightKg = "78.5", goal = Goal.LOSS)

    @Test fun validFormBuildsTrimmedProfile() {
        val p = valid.toProfile()!!
        assertEquals("Priyam", p.name)
        assertEquals(27, p.age)
        assertEquals(78.5f, p.weightKg, 0f)
        assertEquals(Goal.LOSS, p.goal)
        assertNull(valid.profileError())
    }

    @Test fun missingOrAbsurdNumbersAreRejectedWithAMessage() {
        assertNotNull(OnboardingForm().profileError())
        assertNotNull(valid.copy(age = "5").profileError())
        assertNotNull(valid.copy(age = "150").profileError())
        assertNotNull(valid.copy(heightCm = "17").profileError())
        assertNotNull(valid.copy(weightKg = "5").profileError())
        assertNotNull(valid.copy(weightKg = "abc").profileError())
        assertNull(valid.copy(age = "5").toProfile())
    }

    @Test fun nameIsOptional() {
        assertNotNull(valid.copy(name = "").toProfile())
    }
}
