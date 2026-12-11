package io.github.shivytyahoo.glidetube.data.model

import io.github.shivytyahoo.glidetube.innertube.pages.VideoDescriptionPage
import io.github.shivytyahoo.glidetube.innertube.pages.parseYouTubeViewCount
import io.github.shivytyahoo.glidetube.innertube.pages.reel.ReelEntry
import io.github.shivytyahoo.glidetube.innertube.pages.reel.ReelLockup
import io.github.shivytyahoo.glidetube.innertube.pages.reel.reelPosterUrl
import io.github.shivytyahoo.glidetube.utils.ThumbnailUrlResolver
import io.github.shivytyahoo.glidetube.utils.formatViewCount

/**
 * One reel in a Shorts queue. A reel arrives from the sequence as an id and a poster; everything
 * else is filled in as the reel resolves, so every field but those two has an empty default.
 */
data class ShortVideo(
    val id: String,
    val thumbnailUrl: String,
    val title: String = "",
    val channelName: String = "",
    val channelId: String = "",
    val channelThumbnailUrl: String = "",
    val viewCount: Long = 0L,
    val likeCount: Long = 0L,
    val commentCount: Long = 0L,
    val durationMs: Long = 0L,
    val description: String = "",
    val uploadDate: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val soundTitle: String = "",
    val soundThumbnailUrl: String = "",
    val soundTarget: String? = null,
    val soundVideoIds: List<String> = emptyList(),
    /** The track's own video from the audio pivot panel header; null for original audio. */
    val soundAudioVideoId: String? = null,
    /** The watch page's description, AI disclosure and music — loaded on demand for the sheet. */
    val descriptionPage: VideoDescriptionPage? = null,
    val playerParams: String? = null,
    val linkedVideo: ShortLinkedVideo? = null,
    // True only on a positive AI identification from the list response that produced this reel
    // (see Video.isAiDisclosed). Unknown stays false: the filter never hides on missing data.
    val isAiDisclosed: Boolean = false,
)

/** The full video a creator linked from their reel. The title is null when YouTube sent none. */
data class ShortLinkedVideo(
    val id: String,
    val title: String?,
)

data class ShortsSequenceResult(
    val shorts: List<ShortVideo>,
    val continuation: String?,
)

fun ReelEntry.toShortVideo(): ShortVideo =
    ShortVideo(
        id = videoId,
        thumbnailUrl = posterUrl ?: reelPosterUrl(videoId),
        playerParams = playerParams,
    )

/** A lockup names the reel and counts its views; its channel arrives when the reel resolves. */
fun ReelLockup.toShortVideo(): ShortVideo =
    ShortVideo(
        id = id,
        thumbnailUrl = ThumbnailUrlResolver.normalizeVideoThumbnail(id, thumbnailUrl.ifBlank { posterUrl }),
        title = title,
        viewCount = viewCount,
        playerParams = playerParams,
    )

fun Video.toShortVideo(): ShortVideo =
    ShortVideo(
        id = id,
        thumbnailUrl = thumbnailUrl,
        title = title,
        channelName = channelName,
        channelId = channelId,
        channelThumbnailUrl = channelThumbnailUrl,
        viewCount = viewCount,
        likeCount = likeCount,
        commentCount = parseYouTubeViewCount(commentCountText),
        durationMs = duration.coerceAtLeast(0) * 1_000L,
        description = description,
        uploadDate = uploadDate,
        timestamp = timestamp,
        isAiDisclosed = isAiDisclosed,
    )

/** The shape the shared sheets, cards and history take. */
fun ShortVideo.toVideo(): Video =
    Video(
        id = id,
        title = title,
        channelName = channelName,
        channelId = channelId,
        thumbnailUrl = thumbnailUrl,
        duration = (durationMs / 1_000L).toInt(),
        viewCount = viewCount,
        likeCount = likeCount,
        uploadDate = uploadDate,
        timestamp = timestamp,
        description = description,
        channelThumbnailUrl = channelThumbnailUrl,
        isShort = true,
        isAiDisclosed = isAiDisclosed,
        commentCountText = commentCount.takeIf { it > 0L }?.let(::formatViewCount).orEmpty(),
    )
