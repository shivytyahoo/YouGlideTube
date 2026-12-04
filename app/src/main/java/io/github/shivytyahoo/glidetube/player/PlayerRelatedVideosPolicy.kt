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
}
