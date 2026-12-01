package io.github.shivytyahoo.glidetube.notification

import android.content.Context
import android.util.Log
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.innertube.YouTube
import io.github.shivytyahoo.glidetube.innertube.pages.CommentInteractionItem
import io.github.shivytyahoo.glidetube.innertube.pages.CommentInteractionKind
import io.github.shivytyahoo.glidetube.utils.ThumbnailUrlResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

private const val TAG = "CommentInteractionCheck"

/** Seen notification ids kept across checks, so an interaction that drops off the feed page and comes back later is never "fresh" again. */
private const val MAX_SEEN_NOTIFICATION_IDS = 2000

/** Baseline for the first check after the recency rule lands: only interactions from the last 48 hours count as new. Later checks use the actual last-check time. */
private const val RECENT_INTERACTION_WINDOW_MS = 48L * 3_600_000L

/**
 * One burst of likes on the same comment must not buzz the phone once per like: at most this
 * many fresh interactions post a system notification per check. The rest still land in the
 * inbox, visible without a buzz, and the summary carries the unread total.
 */
const val MAX_COMMENT_NOTIFICATIONS_PER_CHECK = 5

/** The burst cap, as a pure function so the cap itself is unit-testable. */
internal fun selectInteractionsToPost(entries: List<InboxNotification>): List<InboxNotification> =
    entries.take(MAX_COMMENT_NOTIFICATIONS_PER_CHECK)

/**
 * The one comment-interaction check, shared by the background worker and the manual
 * refresh on the Notifications section: it runs the notifications inbox feed, appends
 * interactions never seen before to the inbox, and saves the seen set. Posting the
 * system notifications stays with the caller — a manual refresh must not buzz the
 * phone — and the first non-empty page only seeds the seen set, so neither caller can
 * spam the whole backlog. Only items the parser fully described (actor, action,
 * target) can be fresh at all; anything else never reaches this list.
 */
suspend fun collectFreshCommentInteractions(context: Context): List<InboxNotification> =
    withContext(Dispatchers.IO) {
        val preferences = PlayerPreferences(context)
        if (!YouTube.isSignedIn()) {
            Log.d(TAG, "Signed out, skipping check")
            return@withContext emptyList()
        }
        val page = YouTube.serverNotifications().getOrNull()
        if (page == null) {
            Log.d(TAG, "Notifications feed failed, next cycle retries")
            return@withContext emptyList()
        }
        val now = System.currentTimeMillis()
        val currentIds = page.items.map { it.notificationId }.toSet()
        if (currentIds.isEmpty()) {
            Log.d(TAG, "Notifications feed empty, leaving state untouched")
            return@withContext emptyList()
        }
        val seen = preferences.commentInteractionSeenIds.first()
        val seeded = preferences.commentInteractionCheckSeeded.first()
        if (!seeded) {
            preferences.setCommentInteractionCheckState(currentIds, seeded = true)
            Log.d(TAG, "Seeded seen set with ${currentIds.size} interactions, not notifying")
            return@withContext emptyList()
        }
        // The seen set only grows: replacing it with the current page would let an
        // interaction that dropped off the feed and came back look fresh again.
        // Only interactions sent since the last successful check count as new. An
        // unparseable send time falls back to now in the parser, so it stays fresh —
        // only a provably old interaction is filtered out.
        val lastCheck =
            preferences.lastCommentInteractionCheckMs.first().takeIf { it > 0 } ?: (now - RECENT_INTERACTION_WINDOW_MS)
        val fresh =
            page.items
                .filter { it.notificationId !in seen }
                .map { item -> item to parseRelativePublishedTime(item.sentText.orEmpty(), now) }
                .filter { (_, sentAt) -> sentAt >= lastCheck }
                .map { (item, sentAt) -> item.toInboxNotification(now, sentAt) }
        if (fresh.isNotEmpty()) {
            preferences.addInboxNotifications(fresh)
        }
        preferences.setCommentInteractionCheckState((currentIds + seen).take(MAX_SEEN_NOTIFICATION_IDS).toSet(), seeded = true)
        Log.d(TAG, "Fresh comment interactions: ${fresh.size} of ${page.items.size}")
        fresh
    }

private fun CommentInteractionItem.toInboxNotification(
    now: Long,
    sentAt: Long,
): InboxNotification {
    val kind =
        when (kind) {
            CommentInteractionKind.VIDEO_REPLY -> InboxKind.VIDEO_REPLY
            CommentInteractionKind.VIDEO_LIKE -> InboxKind.VIDEO_LIKE
            CommentInteractionKind.POST_REPLY -> InboxKind.POST_REPLY
            CommentInteractionKind.POST_LIKE -> InboxKind.POST_LIKE
        }
    return InboxNotification(
        videoId = targetVideoId.orEmpty(),
        channelName = actorName,
        videoTitle = targetTitle.orEmpty(),
        thumbnailUrl =
            targetVideoId?.let { ThumbnailUrlResolver.buildHighQualityYoutubeThumbnail(it) }
                ?: actorAvatarUrl,
        receivedAt = now,
        publishedAt = sentAt,
        kind = kind,
        entryId = notificationId,
        actorName = actorName,
        message = message,
        targetVideoId = targetVideoId,
        targetPostId = targetPostId,
        targetCommentId = targetCommentId,
        targetTitle = targetTitle,
        actorAvatarUrl = actorAvatarUrl,
    )
}
