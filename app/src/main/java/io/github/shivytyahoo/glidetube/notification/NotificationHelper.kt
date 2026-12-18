package io.github.shivytyahoo.glidetube.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale
import coil3.toBitmap
import io.github.shivytyahoo.glidetube.MainActivity
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.data.local.ThumbnailQuality
import io.github.shivytyahoo.glidetube.data.update.AppRelease
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.net.URL

/**
 * Comprehensive notification helper for the app
 * Handles all notification channels and provides methods for showing various notification types
 */
object NotificationHelper {
    // Notification Channel IDs
    const val CHANNEL_DOWNLOADS = "downloads_channel"
    const val CHANNEL_SUBSCRIPTIONS = "subscriptions_channel"
    const val CHANNEL_PLAYBACK = "playback_channel"
    const val CHANNEL_MUSIC_PLAYBACK = "music_playback_channel"
    const val CHANNEL_GENERAL = "general_channel"
    const val CHANNEL_REMINDERS = "reminders_channel"
    const val CHANNEL_UPDATES = "updates_channel"
    const val EXTRA_OPEN_UPDATE = "io.github.shivytyahoo.glidetube.extra.OPEN_UPDATE"
    const val CHANNEL_IMPORTS = "imports_channel"

    // Notification IDs
    const val NOTIFICATION_DOWNLOAD_PROGRESS = 1001
    const val NOTIFICATION_NEW_VIDEO = 2000 // Base ID, per-video IDs are this + (videoId hash & 0xFFFF)
    const val NOTIFICATION_NEW_VIDEO_SUMMARY = 1999 // Group summary; kept below the per-video range
    private const val GROUP_NEW_VIDEOS = "new_videos"

    /** Comment interactions live above the subscription range, so the subscription sync never cancels them. */
    const val NOTIFICATION_COMMENT_INTERACTION = 70000 // Base ID, per-entry IDs are this + (entryId hash & 0xFFFF)
    const val NOTIFICATION_COMMENT_INTERACTION_SUMMARY = 69999 // Group summary; kept below the per-entry range
    private const val GROUP_COMMENT_INTERACTIONS = "comment_interactions"
    const val NOTIFICATION_PLAYBACK = 3001
    const val NOTIFICATION_MUSIC_PLAYBACK = 3002
    const val NOTIFICATION_GENERAL = 4000
    const val NOTIFICATION_REMINDER = 5000
    const val NOTIFICATION_IMPORT_PROGRESS = 6001
    const val NOTIFICATION_IMPORT_COMPLETE = 6002
    private const val NOTIFICATION_BITMAP_MAX_PX = 512

    private var channelsCreated = false

    // Badge sync throttle: the summary re-posts only when the unread set actually
    // changed, or half a minute passed — mark-read bursts used to re-post the tray
    // summary (and re-count the launcher badge) once per entry.
    private var lastBadgeSyncMs = 0L
    private var lastBadgeSignature = ""

    private fun badgeSyncThrottled(signature: String): Boolean {
        val now = System.currentTimeMillis()
        if (signature == lastBadgeSignature && now - lastBadgeSyncMs < 30_000L) return true
        lastBadgeSignature = signature
        lastBadgeSyncMs = now
        return false
    }

    /**
     * Initialize all notification channels
     * Should be called once when the app starts (e.g., in Application.onCreate())
     */
    fun createNotificationChannels(context: Context) {
        if (channelsCreated) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // Downloads channel - High importance for active downloads
            val downloadsChannel =
                NotificationChannel(
                    CHANNEL_DOWNLOADS,
                    context.getString(R.string.notification_channel_downloads),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = context.getString(R.string.notification_channel_downloads_description)
                    setShowBadge(true)
                    enableLights(true)
                    enableVibration(false)
                }

            // Subscriptions channel - Default importance for new videos
            val subscriptionsChannel =
                NotificationChannel(
                    CHANNEL_SUBSCRIPTIONS,
                    context.getString(R.string.notification_channel_new_videos),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = context.getString(R.string.notification_channel_new_videos_description)
                    setShowBadge(true)
                    enableLights(true)
                    enableVibration(true)
                }

            // Video playback channel - Low importance for background playback
            val playbackChannel =
                NotificationChannel(
                    CHANNEL_PLAYBACK,
                    context.getString(R.string.notification_channel_video_playback),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = context.getString(R.string.notification_channel_video_playback_description)
                    setShowBadge(false)
                    enableLights(false)
                    enableVibration(false)
                }

            // Music playback channel - Low importance for background music
            val musicPlaybackChannel =
                NotificationChannel(
                    CHANNEL_MUSIC_PLAYBACK,
                    context.getString(R.string.notification_channel_music_playback),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = context.getString(R.string.notification_channel_music_playback_description)
                    setShowBadge(false)
                    enableLights(false)
                    enableVibration(false)
                }

            // General notifications channel
            val generalChannel =
                NotificationChannel(
                    CHANNEL_GENERAL,
                    context.getString(R.string.notification_channel_general),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = context.getString(R.string.notification_channel_general_description)
                    setShowBadge(true)
                }

            val remindersChannel =
                NotificationChannel(
                    CHANNEL_REMINDERS,
                    context.getString(R.string.notification_channel_reminders),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.notification_channel_break_reminders_description)
                    setShowBadge(true)
                }

            // Updates channel
            val updatesChannel =
                NotificationChannel(
                    CHANNEL_UPDATES,
                    context.getString(R.string.notification_channel_updates),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = context.getString(R.string.notification_channel_updates_description)
                    setShowBadge(true)
                }

            val importsChannel =
                NotificationChannel(
                    CHANNEL_IMPORTS,
                    context.getString(R.string.notification_channel_imports),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = context.getString(R.string.notification_channel_import_description)
                    setShowBadge(false)
                    enableLights(false)
                    enableVibration(false)
                }

            notificationManager.createNotificationChannels(
                listOf(
                    downloadsChannel,
                    subscriptionsChannel,
                    playbackChannel,
                    musicPlaybackChannel,
                    generalChannel,
                    remindersChannel,
                    updatesChannel,
                    importsChannel,
                ),
            )

            channelsCreated = true
        }
    }

    /**
     * Check if notification permission is granted (Android 13+)
     */
    suspend fun hasNotificationPermission(context: Context): Boolean {
        if (!PlayerPreferences(context).notificationsEnabled.first()) {
            return false
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    // ========== IMPORT NOTIFICATIONS ==========

    /**
     * Show (or update) the import-in-progress notification.
     * When total == 0 the progress bar is indeterminate.
     */
    suspend fun showImportProgress(
        context: Context,
        label: String,
        current: Int,
        total: Int,
    ) {
        if (!hasNotificationPermission(context)) return
        val contentText = if (total > 0) "$current / $total" else "Starting…"
        val builder =
            NotificationCompat
                .Builder(context, CHANNEL_IMPORTS)
                .setSmallIcon(R.drawable.ic_launcher_dynamic_foreground)
                .setContentTitle(context.getString(R.string.notification_importing, label))
                .setContentText(contentText)
                .apply {
                    if (total > 0) {
                        setProgress(total, current, false)
                    } else {
                        setProgress(0, 0, true)
                    }
                }.setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        NotificationManagerCompat.from(context).notify(NOTIFICATION_IMPORT_PROGRESS, builder.build())
    }

    /** Replace the progress notification with a one-shot completion notification. */
    suspend fun showImportComplete(
        context: Context,
        label: String,
        count: Int,
        message: String? = null,
    ) {
        if (!hasNotificationPermission(context)) return
        // cancel progress first
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_IMPORT_PROGRESS)
        val builder =
            NotificationCompat
                .Builder(context, CHANNEL_IMPORTS)
                .setSmallIcon(R.drawable.ic_launcher_dynamic_foreground)
                .setContentTitle(context.getString(R.string.notification_import_complete))
                .setContentText(message ?: context.getString(R.string.notification_imported, count, label.lowercase()))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
        NotificationManagerCompat.from(context).notify(NOTIFICATION_IMPORT_COMPLETE, builder.build())
    }

    /** Cancel the ongoing import progress notification (e.g. on error). */
    fun cancelImportNotification(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_IMPORT_PROGRESS)
    }

    // ========== DOWNLOAD NOTIFICATIONS ==========

    /**
     * Show download progress notification
     */
    suspend fun showDownloadProgress(
        context: Context,
        videoTitle: String,
        progress: Int,
        downloadSpeed: String? = null,
        largeIcon: Bitmap? = null,
        downloadId: Long = -1,
        notificationId: Int = NOTIFICATION_DOWNLOAD_PROGRESS,
    ) {
        if (!hasNotificationPermission(context)) return

        val cancelIntent =
            Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_CANCEL_DOWNLOAD
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
                putExtra(NotificationActionReceiver.EXTRA_DOWNLOAD_ID, downloadId)
            }
        val cancelPendingIntent =
            PendingIntent.getBroadcast(
                context,
                notificationId,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val contentText =
            if (downloadSpeed != null) {
                "$progress% • $downloadSpeed"
            } else {
                "$progress%"
            }

        val builder =
            NotificationCompat
                .Builder(context, CHANNEL_DOWNLOADS)
                .setSmallIcon(R.drawable.ic_launcher_dynamic_foreground)
                .setContentTitle(context.getString(R.string.notification_downloading, videoTitle))
                .setContentText(contentText)
                .setProgress(100, progress, false)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(
                    android.R.drawable.ic_delete,
                    context.getString(R.string.cancel),
                    cancelPendingIntent,
                ).setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)

        if (largeIcon != null) {
            builder.setLargeIcon(largeIcon)
        }

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }

    // ========== SUBSCRIPTION NOTIFICATIONS ==========

    /**
     * Represents a single new video found during a subscription check cycle.
     */
    data class NewVideoEntry(
        val channelName: String,
        val videoTitle: String,
        val videoId: String,
        val thumbnailUrl: String?,
    )

    /** Stable tray id for one subscription video; the summary (1999) sits below this range. */
    private fun videoNotificationId(videoId: String): Int = NOTIFICATION_NEW_VIDEO + videoId.hashCode().and(0xFFFF)

    /**
     * One child notification for one unread subscription video. The first post alerts;
     * re-posts (same id) stay silent when [alertOnce] is true, so re-syncing the tray
     * never buzzes the phone again.
     */
    private suspend fun postSubscriptionVideoNotification(
        context: Context,
        manager: NotificationManagerCompat,
        videoId: String,
        channelName: String,
        videoTitle: String,
        thumbnailUrl: String?,
        alertOnce: Boolean,
    ) {
        val notifId = videoNotificationId(videoId)
        val watchIntent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("notification_video_id", videoId)
                putExtra("video_id", videoId)
                putExtra("video_title", videoTitle)
            }
        val watchPendingIntent =
            PendingIntent.getActivity(
                context,
                notifId,
                watchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val builder =
            NotificationCompat
                .Builder(context, CHANNEL_SUBSCRIPTIONS)
                .setSmallIcon(R.drawable.ic_launcher_dynamic_foreground)
                .setContentTitle(channelName)
                .setContentText(videoTitle)
                .setContentIntent(watchPendingIntent)
                .setAutoCancel(true)
                .setOnlyAlertOnce(alertOnce)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_SOCIAL)
                .setGroup(GROUP_NEW_VIDEOS)
                .setDeleteIntent(dismissVideoDeleteIntent(context, videoId))
        thumbnailUrl?.let { url ->
            getBitmapFromUrl(context, url, followThumbnailSetting = true)?.let { bm ->
                builder.setLargeIcon(bm)
                builder.setStyle(
                    NotificationCompat.BigPictureStyle().bigPicture(bm).bigLargeIcon(null as Bitmap?),
                )
            }
        }
        manager.notify(notifId, builder.build())
    }

    /**
     * Dispatcher for subscription update notifications.
     */
    suspend fun showSubscriptionUpdates(
        context: Context,
        videos: List<NewVideoEntry>,
    ) {
        if (!hasNotificationPermission(context)) return
        if (!PlayerPreferences(context).notifNewVideosEnabled.first()) return
        if (videos.isEmpty()) return

        val manager = NotificationManagerCompat.from(context)

        videos.forEach { v ->
            postSubscriptionVideoNotification(
                context,
                manager,
                v.videoId,
                v.channelName,
                v.videoTitle,
                v.thumbnailUrl,
                alertOnce = false,
            )
        }

        // The summary carries the count everywhere: the tray badge and the in-app bell
        // both read the unread inbox total, never just this batch.
        syncSubscriptionSummary(context)
    }

    /**
     * The one number the launcher badge and the in-app bell both show: the unread inbox
     * total. Re-posts the group summary with that number whenever the inbox changes, and
     * removes it once nothing is unread — so the tray and the bell can never disagree,
     * and the count only drops when the user clears something. It also keeps one child
     * notification per unread video: Samsung's badge counts the active notifications in
     * the shade, and a group summary on its own has nothing to count.
     */
    suspend fun syncSubscriptionSummary(context: Context) {
        if (!hasNotificationPermission(context)) return
        val manager = NotificationManagerCompat.from(context)
        val unread =
            PlayerPreferences(context).inboxNotifications.first().filter { !it.read && !it.isCommentInteraction }
        if (badgeSyncThrottled("subs:" + unread.map { it.stableId }.sorted().joinToString(","))) return
        // Reconcile the children first: drop stale ones (watched or cleared since the
        // last sync) and post the missing ones silently, so the shade always carries
        // exactly the unread videos — that is what the badge counts.
        val activeIds = manager.activeNotifications.map { it.id }.toSet()
        val unreadIds = unread.map { videoNotificationId(it.videoId) }.toSet()
        activeIds
            .filter { it in NOTIFICATION_NEW_VIDEO..(NOTIFICATION_NEW_VIDEO + 0xFFFF) && it !in unreadIds }
            .forEach { manager.cancel(it) }
        unread.forEach { entry ->
            val id = videoNotificationId(entry.videoId)
            if (id !in activeIds) {
                postSubscriptionVideoNotification(
                    context,
                    manager,
                    entry.videoId,
                    entry.channelName,
                    entry.videoTitle,
                    entry.thumbnailUrl,
                    alertOnce = true,
                )
            }
        }
        if (unread.isEmpty()) {
            manager.cancel(NOTIFICATION_NEW_VIDEO_SUMMARY)
            return
        }
        val summaryIntent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        val summaryPendingIntent =
            PendingIntent.getActivity(
                context,
                NOTIFICATION_NEW_VIDEO_SUMMARY,
                summaryIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val inboxStyle =
            NotificationCompat
                .InboxStyle()
                .setBigContentTitle(
                    context.resources.getQuantityString(
                        R.plurals.notification_new_videos_from_subscriptions,
                        unread.size,
                        unread.size,
                    ),
                )
        unread.take(6).forEach { v ->
            inboxStyle.addLine("${v.channelName}: ${v.videoTitle}")
        }
        if (unread.size > 6) {
            inboxStyle.setSummaryText(context.getString(R.string.notification_more, unread.size - 6))
        }
        val summaryNotification =
            NotificationCompat
                .Builder(context, CHANNEL_SUBSCRIPTIONS)
                .setSmallIcon(R.drawable.ic_launcher_dynamic_foreground)
                .setContentTitle(context.getString(R.string.notification_new_videos))
                .setContentText(
                    context.resources.getQuantityString(
                        R.plurals.notification_new_videos_from_subscriptions,
                        unread.size,
                        unread.size,
                    ),
                ).setContentIntent(summaryPendingIntent)
                .setDeleteIntent(clearInboxDeleteIntent(context))
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_SOCIAL)
                .setStyle(inboxStyle)
                .setGroup(GROUP_NEW_VIDEOS)
                .setGroupSummary(true)
                .setNumber(unread.size)
                .build()
        manager.notify(NOTIFICATION_NEW_VIDEO_SUMMARY, summaryNotification)
    }

    /** Swiping one tray notification removes that video from the inbox, then re-syncs the count. */
    suspend fun dismissInboxVideo(
        context: Context,
        videoId: String,
    ) {
        cancelNotification(context, NOTIFICATION_NEW_VIDEO + videoId.hashCode().and(0xFFFF))
        PlayerPreferences(context).removeInboxNotification(videoId)
        syncSubscriptionSummary(context)
    }

    /** Clearing the tray summary (or Clear all in the app) removes every inbox entry and its tray row. */
    suspend fun clearInboxAndTray(context: Context) {
        val preferences = PlayerPreferences(context)
        val entries = preferences.inboxNotifications.first()
        entries.forEach { entry ->
            if (entry.isCommentInteraction) {
                cancelNotification(context, commentNotificationId(entry.stableId))
            } else {
                cancelNotification(context, NOTIFICATION_NEW_VIDEO + entry.videoId.hashCode().and(0xFFFF))
            }
        }
        cancelNotification(context, NOTIFICATION_NEW_VIDEO_SUMMARY)
        cancelNotification(context, NOTIFICATION_COMMENT_INTERACTION_SUMMARY)
        preferences.clearInboxNotifications()
    }

    private fun clearInboxDeleteIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            NOTIFICATION_NEW_VIDEO_SUMMARY,
            Intent(context, NotificationDismissReceiver::class.java).apply {
                action = NotificationDismissReceiver.ACTION_CLEAR_INBOX
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun dismissVideoDeleteIntent(
        context: Context,
        videoId: String,
    ): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            NOTIFICATION_NEW_VIDEO + videoId.hashCode().and(0xFFFF),
            Intent(context, NotificationDismissReceiver::class.java).apply {
                action = NotificationDismissReceiver.ACTION_DISMISS_VIDEO
                putExtra(NotificationDismissReceiver.EXTRA_VIDEO_ID, videoId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /**
     * Show notification for new video from subscribed channel
     */
    suspend fun showNewVideoNotification(
        context: Context,
        channelName: String,
        videoTitle: String,
        videoId: String,
        thumbnailUrl: String? = null,
        channelId: String,
    ) {
        if (!hasNotificationPermission(context)) return
        if (!PlayerPreferences(context).notifNewVideosEnabled.first()) return

        // Generate unique notification ID based on video ID
        val notificationId = NOTIFICATION_NEW_VIDEO + videoId.hashCode().and(0xFFFF)

        // Intent to open the video
        val watchIntent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("notification_video_id", videoId)
                putExtra("video_id", videoId)
                putExtra("video_title", videoTitle)
            }
        val watchPendingIntent =
            PendingIntent.getActivity(
                context,
                notificationId,
                watchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val builder =
            NotificationCompat
                .Builder(context, CHANNEL_SUBSCRIPTIONS)
                .setSmallIcon(R.drawable.ic_launcher_dynamic_foreground)
                .setContentTitle(channelName)
                .setContentText(videoTitle)
                .setContentIntent(watchPendingIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_SOCIAL)
                .setGroup("new_videos")

        // Try to load thumbnail
        thumbnailUrl?.let { url ->
            val bitmap = getBitmapFromUrl(context, url, followThumbnailSetting = true)
            bitmap?.let {
                builder.setLargeIcon(it)
                builder.setStyle(
                    NotificationCompat
                        .BigPictureStyle()
                        .bigPicture(it)
                        .bigLargeIcon(null as Bitmap?),
                )
            }
        }

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }

    /**
     * Show grouped notification summary for multiple new videos
     */
    suspend fun showNewVideosSummary(
        context: Context,
        videoCount: Int,
    ) {
        if (!hasNotificationPermission(context)) return
        if (!PlayerPreferences(context).notifNewVideosEnabled.first()) return

        val summaryNotification =
            NotificationCompat
                .Builder(context, CHANNEL_SUBSCRIPTIONS)
                .setSmallIcon(R.drawable.ic_launcher_dynamic_foreground)
                .setContentTitle(context.getString(R.string.notification_new_videos))
                .setContentText(
                    context.resources.getQuantityString(
                        R.plurals.notification_new_videos_from_subscriptions,
                        videoCount,
                        videoCount,
                    ),
                ).setGroup("new_videos")
                .setGroupSummary(true)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_NEW_VIDEO, summaryNotification)
    }

    // ========== COMMENT INTERACTION NOTIFICATIONS ==========

    /** Stable tray id for one comment interaction; the summary (69999) sits below this range. */
    private fun commentNotificationId(entryId: String): Int = NOTIFICATION_COMMENT_INTERACTION + entryId.hashCode().and(0xFFFF)

    /**
     * One child notification for one unread comment interaction. The first post alerts;
     * re-posts (same id) stay silent when [alertOnce] is true, so re-syncing the tray
     * never buzzes the phone again. Tapping opens the video's comments, or the post's
     * comments for a community-post interaction.
     */
    private suspend fun postCommentInteractionNotification(
        context: Context,
        manager: NotificationManagerCompat,
        entry: InboxNotification,
        alertOnce: Boolean,
    ) {
        val notifId = commentNotificationId(entry.stableId)
        val tapIntent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("notification_entry_id", entry.stableId)
                entry.targetCommentId?.let { putExtra("notification_comment_id", it) }
                if (entry.targetPostId != null) {
                    putExtra("notification_comment_post_id", entry.targetPostId)
                    entry.targetChannelId?.let { putExtra("notification_comment_channel_id", it) }
                } else {
                    entry.targetVideoId?.let { putExtra("notification_comment_video_id", it) }
                }
            }
        val tapPendingIntent =
            PendingIntent.getActivity(
                context,
                notifId,
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val builder =
            NotificationCompat
                .Builder(context, CHANNEL_SUBSCRIPTIONS)
                .setSmallIcon(R.drawable.ic_launcher_dynamic_foreground)
                .setContentTitle(entry.actorName ?: context.getString(R.string.notification_comment_activity))
                .setContentText(entry.message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(entry.message))
                .setContentIntent(tapPendingIntent)
                .setAutoCancel(true)
                .setOnlyAlertOnce(alertOnce)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_SOCIAL)
                .setGroup(GROUP_COMMENT_INTERACTIONS)
                .setDeleteIntent(dismissCommentEntryDeleteIntent(context, entry.stableId))
        entry.thumbnailUrl?.let { url ->
            getBitmapFromUrl(context, url, followThumbnailSetting = true)?.let { bm ->
                builder.setLargeIcon(bm)
            }
        }
        manager.notify(notifId, builder.build())
    }

    /** Dispatcher for comment interaction notifications; the caller already applied the per-check cap. */
    suspend fun showCommentInteractions(
        context: Context,
        entries: List<InboxNotification>,
    ) {
        if (!hasNotificationPermission(context)) return
        if (!PlayerPreferences(context).notifCommentInteractionsEnabled.first()) return
        if (entries.isEmpty()) return

        val manager = NotificationManagerCompat.from(context)
        entries.forEach { entry ->
            postCommentInteractionNotification(context, manager, entry, alertOnce = false)
        }
        // The summary carries the count everywhere: the tray badge and the in-app bell
        // both read the unread inbox total, never just this batch.
        syncCommentInteractionSummary(context)
    }

    /**
     * The comment-interaction half of the unread inbox total, as a tray group: one child
     * per unread interaction plus a summary carrying the count. Mirrors
     * [syncSubscriptionSummary] on its own id range, so the two groups never cancel
     * each other's children.
     */
    suspend fun syncCommentInteractionSummary(context: Context) {
        if (!hasNotificationPermission(context)) return
        val manager = NotificationManagerCompat.from(context)
        val unread =
            PlayerPreferences(context).inboxNotifications.first().filter { !it.read && it.isCommentInteraction }
        if (badgeSyncThrottled("comments:" + unread.map { it.stableId }.sorted().joinToString(","))) return
        val activeIds = manager.activeNotifications.map { it.id }.toSet()
        val unreadIds = unread.map { commentNotificationId(it.stableId) }.toSet()
        activeIds
            .filter { it in NOTIFICATION_COMMENT_INTERACTION..(NOTIFICATION_COMMENT_INTERACTION + 0xFFFF) && it !in unreadIds }
            .forEach { manager.cancel(it) }
        unread.forEach { entry ->
            val id = commentNotificationId(entry.stableId)
            if (id !in activeIds) {
                postCommentInteractionNotification(context, manager, entry, alertOnce = true)
            }
        }
        if (unread.isEmpty()) {
            manager.cancel(NOTIFICATION_COMMENT_INTERACTION_SUMMARY)
            return
        }
        val summaryIntent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_notifications", true)
            }
        val summaryPendingIntent =
            PendingIntent.getActivity(
                context,
                NOTIFICATION_COMMENT_INTERACTION_SUMMARY,
                summaryIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val inboxStyle =
            NotificationCompat
                .InboxStyle()
                .setBigContentTitle(
                    context.resources.getQuantityString(
                        R.plurals.notification_comment_interactions_count,
                        unread.size,
                        unread.size,
                    ),
                )
        unread.take(6).forEach { entry ->
            inboxStyle.addLine("${entry.actorName}: ${entry.message}")
        }
        if (unread.size > 6) {
            inboxStyle.setSummaryText(context.getString(R.string.notification_more, unread.size - 6))
        }
        val summaryNotification =
            NotificationCompat
                .Builder(context, CHANNEL_SUBSCRIPTIONS)
                .setSmallIcon(R.drawable.ic_launcher_dynamic_foreground)
                .setContentTitle(context.getString(R.string.notification_comment_activity))
                .setContentText(
                    context.resources.getQuantityString(
                        R.plurals.notification_comment_interactions_count,
                        unread.size,
                        unread.size,
                    ),
                ).setContentIntent(summaryPendingIntent)
                .setDeleteIntent(clearInboxDeleteIntent(context))
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_SOCIAL)
                .setStyle(inboxStyle)
                .setGroup(GROUP_COMMENT_INTERACTIONS)
                .setGroupSummary(true)
                .setNumber(unread.size)
                .build()
        manager.notify(NOTIFICATION_COMMENT_INTERACTION_SUMMARY, summaryNotification)
    }

    /** Swiping one tray notification removes that interaction from the inbox, then re-syncs the count. */
    suspend fun dismissInboxCommentEntry(
        context: Context,
        entryId: String,
    ) {
        cancelNotification(context, commentNotificationId(entryId))
        PlayerPreferences(context).removeInboxNotification(entryId)
        syncCommentInteractionSummary(context)
    }

    private fun dismissCommentEntryDeleteIntent(
        context: Context,
        entryId: String,
    ): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            commentNotificationId(entryId),
            Intent(context, NotificationDismissReceiver::class.java).apply {
                action = NotificationDismissReceiver.ACTION_DISMISS_COMMENT_ENTRY
                putExtra(NotificationDismissReceiver.EXTRA_ENTRY_ID, entryId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    // ========== UPDATE NOTIFICATIONS ==========

    /**
     * Show notification for new app update
     */
    suspend fun showUpdateNotification(
        context: Context,
        release: AppRelease,
    ) {
        if (!hasNotificationPermission(context)) return
        if (!PlayerPreferences(context).notifUpdatesEnabled.first()) return

        val intent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_UPDATE, true)
            }

        val pendingIntent =
            PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val notification =
            NotificationCompat
                .Builder(context, CHANNEL_UPDATES)
                .setSmallIcon(R.drawable.ic_launcher_dynamic_foreground)
                .setContentTitle(context.getString(R.string.notification_update_available, release.version))
                .setContentText(context.getString(R.string.notification_tap_to_update))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .build()

        NotificationManagerCompat.from(context).notify(9999, notification)
    }

    // ========== GENERAL NOTIFICATIONS ==========

    /**
     * Show a simple notification
     */
    suspend fun showSimpleNotification(
        context: Context,
        title: String,
        message: String,
        notificationId: Int = NOTIFICATION_GENERAL,
    ) {
        if (!hasNotificationPermission(context)) return
        if (!PlayerPreferences(context).notifGeneralEnabled.first()) return

        val intent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        val pendingIntent =
            PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val notification =
            NotificationCompat
                .Builder(context, CHANNEL_GENERAL)
                .setSmallIcon(R.drawable.ic_launcher_dynamic_foreground)
                .setContentTitle(title)
                .setContentText(message)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    /**
     * Show watch later reminder notification
     */
    suspend fun showWatchLaterReminder(
        context: Context,
        videoTitle: String,
        videoId: String,
        thumbnailUrl: String? = null,
    ) {
        if (!hasNotificationPermission(context)) return
        if (!PlayerPreferences(context).notifGeneralEnabled.first()) return

        val notificationId = NOTIFICATION_GENERAL + videoId.hashCode().and(0xFFF)

        val watchIntent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("video_id", videoId)
            }
        val watchPendingIntent =
            PendingIntent.getActivity(
                context,
                notificationId,
                watchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val notification =
            NotificationCompat
                .Builder(context, CHANNEL_GENERAL)
                .setSmallIcon(R.drawable.ic_launcher_dynamic_foreground)
                .setContentTitle(context.getString(R.string.notification_watch_later_reminder))
                .setContentText(videoTitle)
                .setContentIntent(watchPendingIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    // ========== UTILITY FUNCTIONS ==========

    /**
     * Cancel a specific notification
     */
    fun cancelNotification(
        context: Context,
        notificationId: Int,
    ) {
        NotificationManagerCompat.from(context).cancel(notificationId)
    }

    /**
     * Show reminder notification (Bedtime, Take a break)
     */
    suspend fun showReminderNotification(
        context: Context,
        title: String,
        message: String,
    ) {
        if (!hasNotificationPermission(context)) return
        if (!PlayerPreferences(context).notifRemindersEnabled.first()) return

        val intent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }

        val pendingIntent =
            PendingIntent.getActivity(
                context,
                0,
                intent,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0,
            )

        val builder =
            NotificationCompat
                .Builder(context, CHANNEL_REMINDERS)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(message)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)

        try {
            with(NotificationManagerCompat.from(context)) {
                notify(NOTIFICATION_REMINDER, builder.build())
            }
        } catch (e: SecurityException) {
            // Should be covered by hasNotificationPermission check, but safety first
            e.printStackTrace()
        }
    }

    suspend fun showUpcomingVideoLiveNotification(
        context: Context,
        videoId: String,
        title: String,
        channelName: String,
        thumbnailUrl: String?,
    ) {
        if (!hasNotificationPermission(context)) return
        if (!PlayerPreferences(context).notifRemindersEnabled.first()) return

        val intent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_video_id", videoId)
            }

        val pendingIntent =
            PendingIntent.getActivity(
                context,
                videoId.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val liveText = context.getString(R.string.notification_channel_live, channelName, title)
        val builder =
            NotificationCompat
                .Builder(context, CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_launcher_dynamic_foreground)
                .setContentTitle(context.getString(R.string.notification_video_live))
                .setContentText(liveText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(liveText))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)

        val bitmap = thumbnailUrl?.let { getBitmapFromUrl(context, it, followThumbnailSetting = true) }
        if (bitmap != null) {
            builder.setLargeIcon(bitmap)
        }

        try {
            with(NotificationManagerCompat.from(context)) {
                notify(NOTIFICATION_REMINDER + videoId.hashCode(), builder.build())
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }

    /**
     * Cancel all notifications
     */
    fun cancelAllNotifications(context: Context) {
        NotificationManagerCompat.from(context).cancelAll()
    }

    /**
     * Load bitmap from URL for notification large icon/picture.
     *
     * Uses the app's shared Coil ImageLoader so notification artwork reuses the memory/disk
     * cache the feed already populated instead of refetching through a second image stack.
     * Hardware bitmaps are disabled because notification bitmaps must be parcelable to
     * SystemUI, and INEXACT precision keeps the "never upscale" behaviour of the previous
     * centerInside/onlyScaleDown request. With [followThumbnailSetting], a viewer who turned
     * thumbnails off gets one only if it is already cached.
     */
    suspend fun getBitmapFromUrl(
        context: Context,
        url: String,
        followThumbnailSetting: Boolean = false,
    ): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                if (url.isEmpty()) return@withContext null
                val cacheOnly =
                    followThumbnailSetting && PlayerPreferences(context).currentThumbnailQuality() == ThumbnailQuality.OFF
                val request =
                    ImageRequest
                        .Builder(context)
                        .data(url)
                        .size(NOTIFICATION_BITMAP_MAX_PX)
                        .scale(Scale.FIT)
                        .precision(Precision.INEXACT)
                        .allowHardware(false)
                        .apply { if (cacheOnly) networkCachePolicy(CachePolicy.DISABLED) }
                        .build()
                (SingletonImageLoader.get(context).execute(request) as? SuccessResult)
                    ?.image
                    ?.toBitmap()
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }
}
