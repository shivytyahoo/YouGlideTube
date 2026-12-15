package io.github.shivytyahoo.glidetube.player.shorts

import androidx.media3.common.PlaybackException

/** A pooled Shorts player failed; [index] and [videoId] name the slot's owner, not the visible reel. */
data class ShortsPlaybackError(
    val index: Int,
    val videoId: String,
    val errorCode: Int,
    val positionMs: Long,
)

/**
 * When a failed reel earns a fresh resolve instead of staying frozen.
 *
 * Only an HTTP refusal is recoverable this way: the URLs were refused, so new URLs from an
 * ungated client can play. A decoder or renderer failure would fail again on the same bytes.
 * The budget is per settle — swiping away and back starts a new one — because the ladder's
 * demoted retry can legitimately hand back the gated client when nothing else serves the
 * reel, and recovery must not loop on it.
 */
internal object ShortsRecoveryPolicy {
    const val MAX_ATTEMPTS_PER_SETTLE = 2

    fun shouldRecover(
        errorCode: Int,
        attemptsUsed: Int,
    ): Boolean =
        errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS &&
            attemptsUsed < MAX_ATTEMPTS_PER_SETTLE

    /**
     * Whether preparing the short a slot already holds must reload it rather than resume it.
     * A healthy slot resumes instantly; a failed, errored or idle one only looks prepared —
     * setting playWhenReady on it plays nothing, which is why swiping back never recovered a
     * frozen reel. Changed URLs reload too, so a fresh resolve is never ignored.
     */
    fun shouldReloadSameVideo(
        failed: Boolean,
        hasPlayerError: Boolean,
        isIdle: Boolean,
        urlsChanged: Boolean,
    ): Boolean = failed || hasPlayerError || isIdle || urlsChanged
}
