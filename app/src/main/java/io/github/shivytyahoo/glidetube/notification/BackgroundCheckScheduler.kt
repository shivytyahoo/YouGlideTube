package io.github.shivytyahoo.glidetube.notification

import android.content.Context
import io.github.shivytyahoo.glidetube.BuildConfig
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.player.TvMemoryPolicy
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectIndexed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Keeps the periodic background checks in step with the notification switches and the check
 * interval, wherever they are changed (settings, onboarding, a restored backup). A check whose
 * notifications are off is cancelled, so YouGlideTube is never woken for a result it would throw away.
 */
internal object BackgroundCheckScheduler {
    fun updateCheckWanted(
        notificationsEnabled: Boolean,
        updatesEnabled: Boolean,
    ): Boolean = notificationsEnabled && updatesEnabled

    fun subscriptionCheckWanted(
        notificationsEnabled: Boolean,
        newVideosEnabled: Boolean,
    ): Boolean = notificationsEnabled && newVideosEnabled

    fun commentInteractionCheckWanted(
        notificationsEnabled: Boolean,
        commentInteractionsEnabled: Boolean,
    ): Boolean = notificationsEnabled && commentInteractionsEnabled

    /**
     * Whether any periodic background check is scheduled at all. Never on TV: a check
     * can fire while the user is watching, and each run starts the full process plus a
     * subscriptions-feed fetch on a box that is already short on RAM. TV instead catches
     * up when the app opens, throttled by the viewer's check interval, feeding the same
     * in-app inbox and rail badge; any periodic schedule a previous version left is
     * cancelled too.
     */
    fun backgroundChecksWanted(isTv: Boolean): Boolean = TvMemoryPolicy.scheduleBackgroundChecks(isTv)

    /**
     * Runs for the life of the process. The first value only confirms the schedule a previous
     * process left (KEEP, so its timer is not reset); later changes replace it.
     */
    suspend fun follow(
        context: Context,
        preferences: PlayerPreferences,
    ) {
        if (!backgroundChecksWanted(TvMemoryPolicy.isTv(context))) {
            if (BuildConfig.UPDATER_ENABLED) {
                UpdateCheckWorker.cancelScheduledChecks(context)
            }
            SubscriptionCheckWorker.cancelScheduledChecks(context)
            CommentInteractionCheckWorker.cancelScheduledChecks(context)
            return
        }
        followChecks(context, preferences)
    }

    private suspend fun followChecks(
        context: Context,
        preferences: PlayerPreferences,
    ) = coroutineScope {
        if (BuildConfig.UPDATER_ENABLED) {
            launch {
                combine(preferences.notificationsEnabled, preferences.notifUpdatesEnabled, ::updateCheckWanted)
                    .distinctUntilChanged()
                    .collectIndexed { index, wanted ->
                        if (wanted) {
                            UpdateCheckWorker.schedulePeriodicCheck(context, reschedule = index > 0)
                        } else {
                            UpdateCheckWorker.cancelScheduledChecks(context)
                        }
                    }
            }
        }
        launch {
            combine(
                preferences.notificationsEnabled,
                preferences.notifNewVideosEnabled,
                preferences.subscriptionCheckIntervalMinutes,
            ) { enabled, newVideos, interval ->
                subscriptionCheckWanted(enabled, newVideos) to interval
            }.distinctUntilChanged()
                .collectIndexed { index, (wanted, interval) ->
                    if (!wanted) {
                        SubscriptionCheckWorker.cancelScheduledChecks(context)
                    } else {
                        SubscriptionCheckWorker.schedulePeriodicCheck(
                            context,
                            reschedule = index > 0,
                            intervalMinutes = interval.toLong(),
                        )
                    }
                }
        }
        launch {
            // The comment-interaction check reuses the subscription check interval: one
            // schedule row for both background feed checks, and one timer to respect.
            combine(
                preferences.notificationsEnabled,
                preferences.notifCommentInteractionsEnabled,
                preferences.subscriptionCheckIntervalMinutes,
            ) { enabled, commentInteractions, interval ->
                commentInteractionCheckWanted(enabled, commentInteractions) to interval
            }.distinctUntilChanged()
                .collectIndexed { index, (wanted, interval) ->
                    if (!wanted) {
                        CommentInteractionCheckWorker.cancelScheduledChecks(context)
                    } else {
                        CommentInteractionCheckWorker.schedulePeriodicCheck(
                            context,
                            reschedule = index > 0,
                            intervalMinutes = interval.toLong(),
                        )
                    }
                }
        }
    }
}
