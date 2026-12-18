package com.noxproject.noxdiet.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** Fingerprint, face or screen-lock PIN, whichever the phone offers. */
object AppLock {
    private const val AUTH = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL

    /** How long the app may sit in the background before it asks again. Camera and picker trips stay under this. */
    const val GRACE_MS = 30_000L

    fun shouldRelock(backgroundedForMs: Long): Boolean = backgroundedForMs >= GRACE_MS

    fun isAvailable(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(AUTH) == BiometricManager.BIOMETRIC_SUCCESS

    fun prompt(activity: FragmentActivity, title: String, onResult: (Boolean) -> Unit) {
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onResult(true)
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onResult(false)
        }
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback)
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setAllowedAuthenticators(AUTH)
            .build()
        prompt.authenticate(info)
    }
}

/** Whether the app is currently unlocked, shared by the activity and the screens. */
class LockState(private val activity: FragmentActivity) {
    var unlocked by mutableStateOf(false)

    fun request(title: String = "Unlock Nox Vis", onResult: (Boolean) -> Unit = {}) {
        AppLock.prompt(activity, title) { ok ->
            if (ok) unlocked = true
            onResult(ok)
        }
    }
}

val LocalLockState = staticCompositionLocalOf<LockState?> { null }
