package com.noxproject.noxdiet.ui.settings

import android.content.ContentResolver
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noxproject.noxdiet.AppContainer
import com.noxproject.noxdiet.ai.AiErrorKind
import com.noxproject.noxdiet.ai.AiException
import com.noxproject.noxdiet.ai.ConnectionTester
import com.noxproject.noxdiet.ai.HttpTransport
import com.noxproject.noxdiet.ai.ModelCatalog
import com.noxproject.noxdiet.ai.TestResult
import com.noxproject.noxdiet.data.backup.BackupException
import com.noxproject.noxdiet.data.backup.BackupFile
import com.noxproject.noxdiet.data.backup.BackupPreview
import com.noxproject.noxdiet.data.backup.ImportMode
import com.noxproject.noxdiet.data.db.SavedMeal
import com.noxproject.noxdiet.data.prefs.AppSettings
import com.noxproject.noxdiet.data.prefs.ProviderType
import com.noxproject.noxdiet.data.prefs.TargetOverrides
import com.noxproject.noxdiet.data.prefs.UserProfile
import com.noxproject.noxdiet.reminders.ReminderMath
import com.noxproject.noxdiet.reminders.ReminderScheduler
import com.noxproject.noxdiet.ui.onboarding.TestStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What an imported file would do, shown before the user chooses Merge or Replace. */
data class ImportPreview(val file: BackupFile, val summary: BackupPreview)

class SettingsViewModel(private val container: AppContainer, private val appContext: android.content.Context) : ViewModel() {
    private val prefs = container.preferences
    private val keys = container.keyStore
    private val repo = container.dietRepository

    val settings: StateFlow<AppSettings?> = prefs.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val savedMeals: StateFlow<List<SavedMeal>> =
        repo.observeSavedMeals().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val keyRevision: StateFlow<Int> = keys.revision

    var tests by mutableStateOf<Map<ProviderType, TestStatus>>(emptyMap())
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var importPreview by mutableStateOf<ImportPreview?>(null)
        private set
    var working by mutableStateOf(false)
        private set

    fun clearMessage() { message = null }

    // region Profile, targets, day

    fun saveProfile(profile: UserProfile) {
        viewModelScope.launch {
            prefs.updateProfile(profile)
            repo.applyCurrentTargetsToDay(repo.currentDateString())
            message = "Profile saved"
        }
    }

    fun saveOverrides(overrides: TargetOverrides) {
        viewModelScope.launch {
            prefs.updateOverrides(overrides)
            repo.applyCurrentTargetsToDay(repo.currentDateString())
            message = "Targets saved"
        }
    }

    fun setDayStartHour(hour: Int) { viewModelScope.launch { prefs.setDayStartHour(hour.coerceIn(0, 11)) } }
    fun setMealCategories(enabled: Boolean) { viewModelScope.launch { prefs.setMealCategoriesEnabled(enabled) } }
    fun setHeroMetric(name: String) { viewModelScope.launch { prefs.setHeroMetric(name) } }
    fun setDesiPortions(on: Boolean) { viewModelScope.launch { prefs.setDesiPortions(on) } }
    fun setShowWaterCard(on: Boolean) { viewModelScope.launch { prefs.setShowWaterCard(on) } }
    fun setTheme(id: String) { viewModelScope.launch { prefs.setTheme(id) } }
    fun setWaterGoal(ml: Int) { viewModelScope.launch { prefs.setWaterGoalMl(ml) } }

    // endregion

    // region AI providers

    fun maskedKey(type: ProviderType): String = keys.masked(type)
    fun hasKey(type: ProviderType): Boolean = keys.hasKey(type)
    fun isInvalid(type: ProviderType): Boolean = keys.isMarkedInvalid(type)

    fun saveKey(type: ProviderType, value: String) {
        keys.setKey(type, value)
        tests = tests - type
        message = if (value.isBlank()) "${type.displayName} key removed" else "${type.displayName} key saved"
    }

    fun saveModel(type: ProviderType, model: String) { viewModelScope.launch { prefs.setModel(type, model) } }
    fun saveLocalUrl(url: String) { viewModelScope.launch { prefs.setLocalUrl(url) } }

    /** Moves a provider up (-1) or down (+1) in the fallback order. */
    fun move(type: ProviderType, delta: Int) {
        val current = settings.value?.fallbackOrder ?: return
        val index = current.indexOf(type)
        val target = index + delta
        if (index < 0 || target !in current.indices) return
        val reordered = current.toMutableList().also { it.add(target, it.removeAt(index)) }
        viewModelScope.launch { prefs.setFallbackOrder(reordered) }
    }

    /** Models each provider said it can use, filled in by Test. Shown as a pick list. */
    var available by mutableStateOf<Map<ProviderType, List<String>>>(emptyMap())
        private set

    /** The last real request result for this provider ("OK" or an error kind) and when it happened. */
    fun lastUse(type: ProviderType): Pair<String, Long>? = keys.lastUse(type)

    /**
     * Saves and checks a key in one step. It asks the provider which models the key can use and tries
     * the best few until one answers, so the person never has to know a model name. A key that is
     * valid is always saved, even when its quota is used up, and the card says which case it is.
     */
    fun test(type: ProviderType, typedKey: String, typedModel: String) {
        val s = settings.value ?: return
        val key = typedKey.ifBlank { keys.getKey(type).orEmpty() }
        val saved = typedModel.ifBlank { s.models[type].orEmpty() }.ifBlank { type.defaultModel }
        if (container.providerFactory.createWith(type, key, saved, s.localUrl) == null) {
            tests = tests + (type to TestStatus.Done(false, if (type == ProviderType.LOCAL) "Enter the server address first." else "Paste a key first."))
            return
        }
        tests = tests + (type to TestStatus.Testing)
        viewModelScope.launch {
            var ids = emptyList<String>()
            var keyWorks = false
            try {
                ids = ModelCatalog.list(type, key, s.localUrl, HttpTransport.defaultClient())
                keyWorks = true
                available = available + (type to ids)
            } catch (e: AiException) {
                // A local server may not list models; anything else here is a real problem with the key or the network.
                if (type != ProviderType.LOCAL || e.kind == AiErrorKind.NETWORK) {
                    if (e.kind == AiErrorKind.INVALID_KEY && typedKey.isBlank() && type != ProviderType.LOCAL) keys.markInvalid(type)
                    tests = tests + (type to TestStatus.Done(false, ConnectionTester.describe(TestResult.Failed(e.kind, e.message.orEmpty()))))
                    return@launch
                }
            }
            // Try the model the person chose first (if it exists), then the best-ranked ones.
            val candidates = buildList {
                if (ids.isEmpty() || ModelCatalog.contains(ids, saved)) add(saved.removePrefix("models/"))
                addAll(ModelCatalog.rank(type, ids).filter { it != saved.removePrefix("models/") }.take(5))
            }.distinct()
            var worked: String? = null
            var lastFailure: TestResult.Failed? = null
            for (candidate in candidates) {
                val provider = container.providerFactory.createWith(type, key, candidate, s.localUrl) ?: break
                when (val r = ConnectionTester.test(provider)) {
                    is TestResult.Ok -> { worked = candidate; break }
                    is TestResult.Failed -> {
                        lastFailure = r
                        if (r.kind != AiErrorKind.MODEL_NOT_FOUND && r.kind != AiErrorKind.RATE_LIMIT && r.kind != AiErrorKind.BAD_REQUEST) break
                    }
                }
            }
            if (keyWorks || worked != null) {
                if (typedKey.isNotBlank() && type != ProviderType.LOCAL) keys.setKey(type, typedKey.trim())
            }
            if (worked != null) {
                prefs.setModel(type, worked)
                keys.recordUse(type, "OK")
                tests = tests + (type to TestStatus.Done(true, "Working. Saved. The model was chosen automatically."))
            } else {
                val failure = lastFailure
                if (failure != null && failure.kind == AiErrorKind.RATE_LIMIT) keys.recordUse(type, AiErrorKind.RATE_LIMIT.name)
                if (failure != null && failure.kind == AiErrorKind.INVALID_KEY && typedKey.isBlank() && type != ProviderType.LOCAL) keys.markInvalid(type)
                val text = when {
                    failure == null -> "No model could be reached."
                    failure.kind == AiErrorKind.RATE_LIMIT -> "The key is valid and saved, but its free tokens or rate limit are used up right now. Nox Vis will use your next provider and try this one again later."
                    else -> ConnectionTester.describe(failure) + if (keyWorks) " The key itself is valid and was saved." else ""
                }
                tests = tests + (type to TestStatus.Done(false, text))
            }
        }
    }

    // endregion

    // region Reminders

    fun setReminders(enabled: Boolean, times: List<String>) {
        val clean = ReminderMath.normalise(times)
        viewModelScope.launch {
            prefs.setReminders(enabled, clean)
            ReminderScheduler.schedule(appContext, enabled, clean)
        }
    }

    fun setAppLock(enabled: Boolean) { viewModelScope.launch { prefs.setAppLockEnabled(enabled) } }

    // endregion

    // region Saved meals

    fun deleteMeal(meal: SavedMeal) { viewModelScope.launch { repo.deleteSavedMeal(meal) } }

    // endregion

    // region Backup

    fun exportJson(resolver: ContentResolver, uri: Uri, includeKeys: Boolean) = writeTo(resolver, uri, "Backup saved") {
        container.backupManager.exportJson(includeKeys)
    }

    fun exportCsv(resolver: ContentResolver, uri: Uri) = writeTo(resolver, uri, "CSV saved") {
        container.backupManager.exportCsv()
    }

    private fun writeTo(resolver: ContentResolver, uri: Uri, done: String, produce: suspend () -> String) {
        viewModelScope.launch {
            working = true
            try {
                val text = produce()
                withContext(Dispatchers.IO) {
                    resolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                        ?: throw BackupException("Couldn't open that file for writing.")
                }
                message = done
            } catch (e: Exception) {
                message = (e as? BackupException)?.message ?: "Couldn't save the file."
            } finally {
                working = false
            }
        }
    }

    fun readBackup(resolver: ContentResolver, uri: Uri) {
        viewModelScope.launch {
            working = true
            try {
                val text = withContext(Dispatchers.IO) {
                    resolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                        ?: throw BackupException("Couldn't open that file.")
                }
                val file = container.backupManager.parse(text)
                importPreview = ImportPreview(file, container.backupManager.preview(file))
            } catch (e: Exception) {
                message = (e as? BackupException)?.message ?: "That doesn't look like a Nox Vis backup."
            } finally {
                working = false
            }
        }
    }

    fun cancelImport() { importPreview = null }

    fun confirmImport(mode: ImportMode, includeKeys: Boolean) {
        val pending = importPreview ?: return
        importPreview = null
        viewModelScope.launch {
            working = true
            try {
                val r = container.backupManager.import(pending.file, mode, includeKeys)
                message = "Imported ${r.daysAdded} days, ${r.entriesAdded} foods, ${r.weightsAdded} weights, ${r.mealsAdded} meals"
            } catch (e: Exception) {
                message = (e as? BackupException)?.message ?: "Import failed. Nothing was changed."
            } finally {
                working = false
            }
        }
    }

    // endregion
}
