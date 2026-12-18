package com.noxproject.noxdiet.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.noxproject.noxdiet.MainActivity
import com.noxproject.noxdiet.R
import com.noxproject.noxdiet.noxContainer
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/** Pure time maths for meal reminders. Times are "HH:mm" strings. */
object ReminderMath {
    fun parse(time: String): LocalTime? = runCatching { LocalTime.parse(time.trim()) }.getOrNull()

    /** Milliseconds until the next reminder strictly after [now], or null if there are no valid times. */
    fun nextDelayMillis(times: List<String>, now: LocalDateTime): Long? {
        val delays = times.mapNotNull { parse(it) }.map { t ->
            var next = now.toLocalDate().atTime(t)
            if (!next.isAfter(now)) next = next.plusDays(1)
            Duration.between(now, next).toMillis()
        }
        return delays.minOrNull()
    }

    /** Sorted, de-duplicated, valid times only, written as HH:mm. */
    fun normalise(times: List<String>): List<String> =
        times.mapNotNull { parse(it) }.distinct().sorted().map { String.format("%02d:%02d", it.hour, it.minute) }
}

object ReminderScheduler {
    private const val WORK_NAME = "meal-reminders"
    const val CHANNEL_ID = "meal_reminders"

    /** Schedules the next reminder, or cancels all of them when reminders are off. */
    fun schedule(context: Context, enabled: Boolean, times: List<String>, now: LocalDateTime = LocalDateTime.now()) {
        val work = WorkManager.getInstance(context.applicationContext)
        val delay = if (enabled) ReminderMath.nextDelayMillis(times, now) else null
        if (delay == null) {
            work.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .build()
        work.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Meal reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "A gentle nudge to log your meals"
                }
            )
        }
    }
}

/** Shows one reminder notification, then schedules the next one. */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val settings = applicationContext.noxContainer().preferences.current()
        if (settings.remindersEnabled) {
            notifyNow(applicationContext)
            ReminderScheduler.schedule(applicationContext, true, settings.reminderTimes)
        }
        return Result.success()
    }

    private fun notifyNow(context: Context) {
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!allowed) return
        ReminderScheduler.ensureChannel(context)
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Nox Vis")
            .setContentText("Time to log what you ate.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(1001, notification)
        } catch (e: SecurityException) {
            // Permission was revoked between the check and the call; nothing to do.
        }
    }
}
