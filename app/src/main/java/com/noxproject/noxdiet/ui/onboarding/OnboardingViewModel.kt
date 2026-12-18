package com.noxproject.noxdiet.ui.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noxproject.noxdiet.AppContainer
import com.noxproject.noxdiet.ai.ConnectionTester
import com.noxproject.noxdiet.ai.TestResult
import com.noxproject.noxdiet.core.NutritionCalculator
import com.noxproject.noxdiet.data.prefs.ProviderType
import com.noxproject.noxdiet.data.prefs.TargetOverrides
import kotlinx.coroutines.launch

sealed interface TestStatus {
    data object Idle : TestStatus
    data object Testing : TestStatus
    data class Done(val ok: Boolean, val message: String) : TestStatus
}

/** Holds everything typed during onboarding and writes it once, at the end. */
class OnboardingViewModel(private val container: AppContainer) : ViewModel() {
    var step by mutableIntStateOf(0)
        private set
    var form by mutableStateOf(OnboardingForm())
        private set
    var targets by mutableStateOf(TargetFields())
        private set
    var keys by mutableStateOf<Map<ProviderType, String>>(emptyMap())
        private set
    var localUrl by mutableStateOf("")
        private set
    var tests by mutableStateOf<Map<ProviderType, TestStatus>>(emptyMap())
        private set
    var saving by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun updateForm(newForm: OnboardingForm) { form = newForm; error = null }
    fun updateTargets(newTargets: TargetFields) { targets = newTargets }
    fun setKey(type: ProviderType, value: String) {
        keys = keys + (type to value)
        tests = tests - type
    }
    fun updateLocalUrl(value: String) { localUrl = value; tests = tests - ProviderType.LOCAL }

    fun next() {
        if (step == 0) {
            val problem = form.profileError()
            if (problem != null) { error = problem; return }
        }
        error = null
        if (step == 1) fillCalculatedTargets()
        step = (step + 1).coerceAtMost(LAST_STEP)
    }

    fun back() { error = null; step = (step - 1).coerceAtLeast(0) }

    /** Skipping any step after the profile keeps the defaults for that step. */
    fun skip() {
        if (step == 1) fillCalculatedTargets()
        error = null
        step = (step + 1).coerceAtMost(LAST_STEP)
    }

    private fun fillCalculatedTargets() {
        val profile = form.toProfile() ?: return
        val t = NutritionCalculator.targets(profile)
        targets = TargetFields(t.kcal.toString(), t.protein.toString(), t.carbs.toString(), t.fat.toString(), t.fiber.toString())
    }

    fun test(type: ProviderType) {
        val key = keys[type].orEmpty()
        val provider = container.providerFactory.createWith(type, key, "", localUrl)
        if (provider == null) {
            val why = if (type == ProviderType.LOCAL) "Enter the server address first." else "Paste a key first."
            tests = tests + (type to TestStatus.Done(false, why))
            return
        }
        tests = tests + (type to TestStatus.Testing)
        viewModelScope.launch {
            val status = when (val r = ConnectionTester.test(provider)) {
                is TestResult.Ok -> TestStatus.Done(true, "Working")
                is TestResult.Failed -> TestStatus.Done(false, ConnectionTester.describe(r))
            }
            tests = tests + (type to status)
        }
    }

    /** Saves profile, targets, keys and server address, then marks onboarding done. */
    fun finish() {
        val profile = form.toProfile()
        if (profile == null) { step = 0; error = form.profileError(); return }
        if (saving) return
        saving = true
        viewModelScope.launch {
            val calculated = NutritionCalculator.targets(profile)
            val typed = TargetOverrides(
                kcal = targets.kcal.trim().toIntOrNull()?.takeIf { it in 500..10000 },
                protein = targets.protein.trim().toIntOrNull()?.takeIf { it in 0..500 },
                carbs = targets.carbs.trim().toIntOrNull()?.takeIf { it in 0..1500 },
                fat = targets.fat.trim().toIntOrNull()?.takeIf { it in 0..500 },
                fiber = targets.fiber.trim().toIntOrNull()?.takeIf { it in 0..200 }
            )
            // Only values the user actually changed become overrides, so later profile edits still recalculate.
            val overrides = TargetOverrides(
                kcal = typed.kcal?.takeIf { it != calculated.kcal },
                protein = typed.protein?.takeIf { it != calculated.protein },
                carbs = typed.carbs?.takeIf { it != calculated.carbs },
                fat = typed.fat?.takeIf { it != calculated.fat },
                fiber = typed.fiber?.takeIf { it != calculated.fiber }
            )
            container.preferences.updateProfile(profile)
            container.preferences.updateOverrides(overrides)
            keys.forEach { (type, value) -> if (value.isNotBlank()) container.keyStore.setKey(type, value) }
            if (localUrl.isNotBlank()) container.preferences.setLocalUrl(localUrl.trim())
            container.preferences.setOnboardingDone(true)
            saving = false
        }
    }

    companion object {
        const val LAST_STEP = 4
    }
}
