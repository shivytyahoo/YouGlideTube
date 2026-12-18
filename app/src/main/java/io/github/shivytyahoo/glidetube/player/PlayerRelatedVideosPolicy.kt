package io.github.shivytyahoo.glidetube.player

import io.github.shivytyahoo.glidetube.data.engagement.FeedExclusions
import io.github.shivytyahoo.glidetube.data.model.Video

object PlayerRelatedVideosPolicy {
    fun select(
        videoId: String,
        primary: List<Video>,
        fallback: List<Video>,
        current: List<Video>,
        shortsEnabled: Boolean = true,
        exclusions: FeedExclusions = FeedExclusions.NONE,
        aiFilterEnabled: Boolean = false,
    ): List<Video> =
        sequenceOf(primary, fallback, current)
            .map { candidates -> sanitize(videoId, candidates, shortsEnabled, exclusions, aiFilterEnabled) }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()

    /**
     * [exclusions] drops what the viewer hid, a blocked creator or a video marked not interested,
     * the way the home feed already drops it. It matters beyond the cards on screen: this same list
     * seeds autoplay and the queue, so leaving a hidden video in it would keep playing it (#1031).
     * [aiFilterEnabled] drops positively AI-disclosed videos the same way; unknowns keep showing.
     */
    fun sanitize(
        videoId: String,
        candidates: List<Video>,
        shortsEnabled: Boolean = true,
        exclusions: FeedExclusions = FeedExclusions.NONE,
        aiFilterEnabled: Boolean = false,
    ): List<Video> =
        candidates
            .filter { it.id.isNotBlank() && it.id != videoId }
            .filter { shortsEnabled || !it.isShort }
            .filterNot { exclusions.hidesFromRecommendations(it) }
            .filterNot { aiFilterEnabled && it.isAiDisclosed }
            .distinctBy { it.id }

    /** [sanitize] against a live [source]; a null source hides nothing. */
    suspend fun sanitizeHidden(
        videoId: String,
        candidates: List<Video>,
        source: FeedExclusionsSource?,
        aiFilterEnabled: Boolean = false,
    ): List<Video> = sanitize(videoId, candidates, exclusions = source?.current() ?: FeedExclusions.NONE, aiFilterEnabled = aiFilterEnabled)

    /**
     * A continuation page folded onto the list already on screen: the fresh videos are sanitized
     * exactly like the first page, then anything already showing (or the video itself) is dropped,
     * so a page that repeats the first page's tail never doubles a card. The current list keeps
     * its order; fresh videos append after it.
     *
     * With a finite [maxRetained] the window slides: the fresh tail stays whole and the
     * same count leaves the head, so the rail keeps paging without retaining every page
     * of a long session. [alreadySeen] carries ids the window has dropped, so a later
     * page cannot re-add a card the viewer already scrolled past.
     *
     * [protectedHeadCount] is the first index the viewer is looking at or focused on.
     * Trimming never crosses it: the fresh page still appends in the same row, the list
     * simply retains past [maxRetained] until browsing moves right or the rail closes,
     * instead of removing the focused card from under the remote.
     */
    fun appendMore(
        videoId: String,
        current: List<Video>,
        fresh: List<Video>,
        shortsEnabled: Boolean = true,
        exclusions: FeedExclusions = FeedExclusions.NONE,
        aiFilterEnabled: Boolean = false,
        maxRetained: Int = Int.MAX_VALUE,
        alreadySeen: Set<String> = emptySet(),
        protectedHeadCount: Int = Int.MAX_VALUE,
    ): List<Video> {
        val seen = current.mapTo(HashSet()) { it.id } + alreadySeen
        val appended =
            sanitize(videoId, fresh, shortsEnabled, exclusions, aiFilterEnabled)
                .filterNot { it.id in seen }
        val combined = current + appended
        if (combined.size <= maxRetained) return combined
        val dropCount = minOf(combined.size - maxRetained, protectedHeadCount.coerceAtLeast(0))
        if (dropCount <= 0) return combined
        return ArrayList(combined.subList(dropCount, combined.size))
    }
}
