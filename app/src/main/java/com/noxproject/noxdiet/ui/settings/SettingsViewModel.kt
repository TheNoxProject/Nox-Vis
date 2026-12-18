package com.noxproject.noxdiet.ui.settings

import android.content.ContentResolver
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noxproject.noxdiet.AppContainer
import com.noxproject.noxdiet.ai.ConnectionTester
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

    /** Tests the typed key if there is one, otherwise the saved key. */
    fun test(type: ProviderType, typedKey: String, typedModel: String) {
        val s = settings.value ?: return
        val key = typedKey.ifBlank { keys.getKey(type).orEmpty() }
        val model = typedModel.ifBlank { s.models[type].orEmpty() }
        val provider = container.providerFactory.createWith(type, key, model, s.localUrl)
        if (provider == null) {
            tests = tests + (type to TestStatus.Done(false, if (type == ProviderType.LOCAL) "Enter the server address first." else "Paste a key first."))
            return
        }
        tests = tests + (type to TestStatus.Testing)
        viewModelScope.launch {
            val status = when (val r = ConnectionTester.test(provider)) {
                is TestResult.Ok -> TestStatus.Done(true, "Working")
                is TestResult.Failed -> {
                    if (r.kind == com.noxproject.noxdiet.ai.AiErrorKind.INVALID_KEY && typedKey.isBlank() && type != ProviderType.LOCAL) {
                        keys.markInvalid(type)
                    }
                    TestStatus.Done(false, ConnectionTester.describe(r))
                }
            }
            tests = tests + (type to status)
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
