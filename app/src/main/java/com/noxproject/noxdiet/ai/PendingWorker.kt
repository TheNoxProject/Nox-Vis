package com.noxproject.noxdiet.ai

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.noxproject.noxdiet.noxContainer
import java.util.concurrent.TimeUnit

/** Resolves foods that were typed or spoken offline, as soon as there is a connection. */
class PendingWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val report = try {
            applicationContext.noxContainer().pendingProcessor.processAll()
        } catch (e: Exception) {
            return Result.retry()
        }
        return if (report.offline) Result.retry() else Result.success()
    }
}

object PendingScheduler {
    private const val NAME = "pending-foods"

    /** Safe to call any number of times; work only runs while the phone is online. */
    fun schedule(context: Context) {
        val request = OneTimeWorkRequestBuilder<PendingWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }
}
