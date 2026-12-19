package com.noxproject.noxdiet

import android.app.Application
import com.noxproject.noxdiet.ai.PendingScheduler
import com.noxproject.noxdiet.reminders.ReminderScheduler
import kotlinx.coroutines.flow.first
import androidx.glance.appwidget.updateAll
import com.noxproject.noxdiet.widget.NoxVisWidget
import kotlinx.coroutines.FlowPreview
import com.noxproject.noxdiet.core.resolvedTargets
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Application entry point. It builds the shared [AppContainer] and loads the bundled seed
 * foods in the background on first run (and after the seed file is updated).
 */
class NoxDietApp : Application() {
    lateinit var container: AppContainer
        private set

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Today's targets follow the profile. A day log made earlier (before onboarding finished, or
        // before a profile edit) must not keep showing old numbers.
        container.appScope.launch {
            runCatching {
                combine(
                    container.dietRepository.logicalDateFlow(),
                    container.preferences.settings.map { it.resolvedTargets() }.distinctUntilChanged()
                ) { date, _ -> date }.collect { container.dietRepository.applyCurrentTargetsToDay(it) }
            }
        }
        // Keep the home screen widget in step with today's log and the chosen theme.
        container.appScope.launch {
            runCatching {
                combine(
                    container.dietRepository.observeToday(),
                    container.preferences.settings.map { it.themeId }
                ) { day, theme -> Triple(day.totals, day.dayLog.targetKcal, theme) }
                    .debounce(500)
                    .collect { NoxVisWidget().updateAll(this@NoxDietApp) }
            }
        }
        container.appScope.launch {
            // A seed-loading failure must never crash the app; the AI and manual entry still work.
            runCatching { container.seedLoader.ensureLoaded() }
            // Re-arm meal reminders from the saved settings (a reboot or update clears scheduled work).
            runCatching {
                val st = container.preferences.settings.first()
                ReminderScheduler.schedule(this@NoxDietApp, st.remindersEnabled, st.reminderTimes)
            }
            // Foods typed offline last time may still be waiting for a connection.
            runCatching {
                if (container.dietRepository.pendingEntries().isNotEmpty()) PendingScheduler.schedule(this@NoxDietApp)
            }
        }
    }
}
