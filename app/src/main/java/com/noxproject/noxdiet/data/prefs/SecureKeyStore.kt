package com.noxproject.noxdiet.data.prefs

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Stores the user's API keys encrypted with a key held in the Android Keystore.
 * Keys are never logged, never put in the settings DataStore and never included in cloud backup.
 */
class SecureKeyStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = openPrefs()

    private val _revision = MutableStateFlow(0)

    /** Increases every time a key changes, so screens can refresh their "key saved" state. */
    val revision: StateFlow<Int> = _revision.asStateFlow()

    fun getKey(provider: ProviderType): String? =
        prefs.getString(keyName(provider), null)?.takeIf { it.isNotBlank() }

    fun hasKey(provider: ProviderType): Boolean = getKey(provider) != null

    /** Saves a key. A blank value removes it. A new key clears any "invalid" mark. */
    fun setKey(provider: ProviderType, value: String) {
        val trimmed = value.trim()
        prefs.edit().apply {
            if (trimmed.isEmpty()) remove(keyName(provider)) else putString(keyName(provider), trimmed)
            remove(invalidName(provider))
        }.apply()
        _revision.value = _revision.value + 1
    }

    fun clearKey(provider: ProviderType) = setKey(provider, "")

    /** Set when a provider answers 401 or 403, so the fallback chain skips it and Settings can say why. */
    fun markInvalid(provider: ProviderType) {
        prefs.edit().putBoolean(invalidName(provider), true).apply()
        _revision.value = _revision.value + 1
    }

    fun isMarkedInvalid(provider: ProviderType): Boolean = prefs.getBoolean(invalidName(provider), false)

    /** Remembers how the last real request to this provider went ("OK" or an error kind name) and when. */
    fun recordUse(provider: ProviderType, result: String) {
        prefs.edit().putString(useName(provider), "$result|${System.currentTimeMillis()}").apply()
        _revision.value = _revision.value + 1
    }

    /** The last recorded result and its time in milliseconds, or null if none. */
    fun lastUse(provider: ProviderType): Pair<String, Long>? {
        val raw = prefs.getString(useName(provider), null) ?: return null
        val parts = raw.split("|")
        val at = parts.getOrNull(1)?.toLongOrNull() ?: return null
        return parts[0] to at
    }

    /** A display-safe version such as "••••a1b2". Never shows more than the last four characters. */
    fun masked(provider: ProviderType): String {
        val key = getKey(provider) ?: return ""
        return if (key.length <= 4) "\u2022\u2022\u2022\u2022" else "\u2022\u2022\u2022\u2022" + key.takeLast(4)
    }

    /** Every saved key by provider id. Only used for an explicit "include keys" backup. */
    fun allKeys(): Map<String, String> =
        ProviderType.entries.mapNotNull { p -> getKey(p)?.let { p.id to it } }.toMap()

    private fun useName(p: ProviderType) = "last_use_${p.id}"

    private fun openPrefs(): SharedPreferences =
        try {
            createPrefs()
        } catch (e: Exception) {
            // The Keystore key can be lost after a restore or a lock-screen change. Start clean
            // rather than crash; the user simply re-enters their keys.
            appContext.deleteSharedPreferences(FILE_NAME)
            createPrefs()
        }

    private fun createPrefs(): SharedPreferences {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            appContext,
            FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private fun keyName(provider: ProviderType) = "key_${provider.id}"
    private fun invalidName(provider: ProviderType) = "invalid_${provider.id}"

    private companion object {
        const val FILE_NAME = "nox_secure_keys"
    }
}
