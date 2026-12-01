package io.github.shivytyahoo.glidetube.data.comments

import kotlinx.serialization.Serializable

/** How long a just-posted own comment stays pinned when the server never returns it. */
internal const val PENDING_OWN_COMMENT_TTL_MS = 7L * 24 * 60 * 60 * 1000

/** How many pinned own comments the store keeps across videos. */
internal const val MAX_PENDING_OWN_COMMENTS = 20

/**
 * A just-posted own top-level comment that the server's list does not carry yet.
 * A fresh 0-like comment drops off the first page (ranking), arrives late
 * (propagation), or never appears at all (a YouTube-side hold — device evidence
 * 2026-12-01: created 200 OK, own=1 once, then own=0 on every load including
 * newest-first, and nowhere in the official app either). The list keeps showing
 * it from this record until the server's own copy appears, or the record expires.
 */
@Serializable
internal data class PendingOwnComment(
    val videoId: String,
    val text: String,
    val author: String,
    val authorThumbnail: String,
    val authorChannelId: String,
    /** The server comment id once the list has carried it; null while the row is local. */
    val serverId: String? = null,
    val postedAtMillis: Long,
)
