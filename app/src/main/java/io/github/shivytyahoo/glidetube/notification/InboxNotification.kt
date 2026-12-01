package io.github.shivytyahoo.glidetube.notification

import kotlinx.serialization.Serializable

/** Which kind of arrival an inbox entry is: a new upload, or an interaction with the user's comment. */
@Serializable
enum class InboxKind {
    NEW_VIDEO,
    VIDEO_REPLY,
    VIDEO_LIKE,
    POST_REPLY,
    POST_LIKE,
}

/**
 * One arrived notification, kept for the in-app Notifications section. System notifications
 * vanish once dismissed, so this is the only record of what arrived — the workers append
 * here at the same time they post the system notification, and a manual refresh on the
 * section appends too. Comment interactions share the list with new uploads, so the
 * unread count and the bell badge stay unified; they are told apart by [kind].
 */
@Serializable
data class InboxNotification(
    val videoId: String,
    val channelName: String,
    val videoTitle: String,
    val thumbnailUrl: String? = null,
    val receivedAt: Long,
    val read: Boolean = false,
    /** Approximate publish time, parsed from the feed's relative "3 days ago"; 0 when unknown. */
    val publishedAt: Long = 0L,
    /** NEW_VIDEO for the subscription entries this list used to hold alone. */
    val kind: InboxKind = InboxKind.NEW_VIDEO,
    /** Stable entry id: the video id for uploads, the notification id for comment interactions. */
    val entryId: String? = null,
    /** Who replied or liked, for comment interactions. */
    val actorName: String? = null,
    /** The feed's short message, e.g. "Alice replied to your comment on \"My video\"". */
    val message: String? = null,
    /** The video the interaction is on, for video comment interactions. */
    val targetVideoId: String? = null,
    /** The community post the interaction is on, for post comment interactions. */
    val targetPostId: String? = null,
    /** The comment the interaction is on, when the feed names it. */
    val targetCommentId: String? = null,
    /** The post owner's channel, resolved at tap time for post interactions. */
    val targetChannelId: String? = null,
    /** The quoted video/post title inside the message, when the message carries one. */
    val targetTitle: String? = null,
    /** The actor's avatar, for comment interactions. */
    val actorAvatarUrl: String? = null,
) {
    /** Newest-first ordering key: the publish time when known, else the arrival time. */
    val effectivePublishedAt: Long get() = if (publishedAt > 0) publishedAt else receivedAt

    /** The key every inbox operation matches on; older entries stored without one fall back to the video id. */
    val stableId: String get() = entryId ?: videoId

    /** True for entries about the user's own comments rather than new uploads. */
    val isCommentInteraction: Boolean get() = kind != InboxKind.NEW_VIDEO
}
