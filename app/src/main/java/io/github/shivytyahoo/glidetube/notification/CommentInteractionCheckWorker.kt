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
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * The comment-interaction check the app never had: the notifications inbox feed runs in
 * the background and announces only the replies and likes to the user's own comments it
 * has not seen before. The first non-empty page only seeds the seen set — announcing the
 * whole backlog on first run would spam every interaction the account already carries —
 * and a burst of likes on one comment posts at most [MAX_COMMENT_NOTIFICATIONS_PER_CHECK]
 * system notifications per check, the rest landing in the inbox only.
 */
class CommentInteractionCheckWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    companion object {
        const val WORK_NAME = "comment_interaction_check_work"
        private const val TAG = "CommentInteractionCheckWorker"

        /** WorkManager rejects periodic work below 15 minutes, so a stale value clamps instead of crashing the scheduler. */
        private const val MIN_INTERVAL_MINUTES = 15L

        /** Schedules the check at [intervalMinutes]; [BackgroundCheckScheduler] decides whether it should run at all. */
        fun schedulePeriodicCheck(
            context: Context,
            reschedule: Boolean,
            intervalMinutes: Long,
        ) {
            val constraints =
                Constraints
                    .Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresBatteryNotLow(true)
                    .build()

            val workRequest =
                PeriodicWorkRequestBuilder<CommentInteractionCheckWorker>(
                    intervalMinutes.coerceAtLeast(MIN_INTERVAL_MINUTES),
                    TimeUnit.MINUTES,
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
            Log.d(TAG, "Scheduled comment interaction check every $intervalMinutes minutes")
        }

        fun cancelScheduledChecks(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            Log.d(TAG, "Cancelled scheduled comment interaction checks")
        }
    }

    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            val preferences = PlayerPreferences(applicationContext)
            if (!preferences.notificationsEnabled.first() || !preferences.notifCommentInteractionsEnabled.first()) {
                Log.d(TAG, "Comment interaction notifications are off, skipping check")
                return@withContext Result.success()
            }
            val fresh = collectFreshCommentInteractions(applicationContext)
            if (fresh.isNotEmpty()) {
                NotificationHelper.showCommentInteractions(applicationContext, selectInteractionsToPost(fresh))
                Log.d(TAG, "Announced ${selectInteractionsToPost(fresh).size} of ${fresh.size} fresh comment interactions")
            }
            Result.success()
        }
}
