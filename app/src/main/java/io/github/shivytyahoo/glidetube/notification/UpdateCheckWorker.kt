package io.github.shivytyahoo.glidetube.notification

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import androidx.work.WorkerParameters
import dagger.hilt.android.EntryPointAccessors
import io.github.shivytyahoo.glidetube.BuildConfig
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.data.update.UpdateAnnouncement
import io.github.shivytyahoo.glidetube.data.update.UpdateEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Worker that checks for application updates in the background.
 */
class UpdateCheckWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    companion object {
        const val WORK_NAME = "update_check_work"
        private const val TAG = "UpdateCheckWorker"

        /** Schedules the 12-hour check; [BackgroundCheckScheduler] decides whether it should run at all. */
        fun schedulePeriodicCheck(
            context: Context,
            reschedule: Boolean,
        ) {
            val constraints =
                Constraints
                    .Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresBatteryNotLow(true)
                    .build()

            val workRequest =
                PeriodicWorkRequestBuilder<UpdateCheckWorker>(
                    12,
                    TimeUnit.HOURS,
                ).setConstraints(constraints)
                    .setBackoffCriteria(
                        BackoffPolicy.EXPONENTIAL,
                        WorkRequest.MIN_BACKOFF_MILLIS,
                        TimeUnit.MILLISECONDS,
                    ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                periodicWorkPolicy(reschedule),
                workRequest,
            )
            Log.d(TAG, "Scheduled update check every 12 hours")
        }

        /**
         * One check now, for the TV catch-up on app open: TV schedules no periodic
         * background work, so opening the app is its only chance to learn of an update.
         */
        suspend fun checkNow(context: Context) {
            if (!BuildConfig.UPDATER_ENABLED || BuildConfig.DEBUG) return
            val preferences = PlayerPreferences(context)
            if (!BackgroundCheckScheduler.updateCheckWanted(
                    preferences.notificationsEnabled.first(),
                    preferences.notifUpdatesEnabled.first(),
                )
            ) {
                return
            }
            val updates =
                EntryPointAccessors.fromApplication(context, UpdateEntryPoint::class.java).updateRepository()
            val release = updates.releaseToAnnounce(UpdateAnnouncement.NOTIFICATION)
            if (release != null) NotificationHelper.showUpdateNotification(context, release)
        }

        fun cancelScheduledChecks(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            Log.d(TAG, "Cancelled scheduled update checks")
        }
    }

    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            checkNow(applicationContext)
            Result.success()
        }
}
