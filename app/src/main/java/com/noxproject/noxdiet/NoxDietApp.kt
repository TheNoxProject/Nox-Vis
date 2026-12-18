package com.noxproject.noxdiet

import android.app.Application
import com.noxproject.noxdiet.ai.PendingScheduler
import com.noxproject.noxdiet.reminders.ReminderScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Application entry point. It builds the shared [AppContainer] and loads the bundled seed
 * foods in the background on first run (and after the seed file is updated).
 */
class NoxDietApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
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
