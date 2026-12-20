package io.github.shivytyahoo.glidetube.data.local

import kotlinx.serialization.Serializable

/**
 * Everything the search feed can be narrowed by. Every field maps to a server-side `params` token
 * except [watchState], which YouTube only honours for a signed-in account, so it is applied to each
 * page against local watch history instead.
 */
@Serializable
data class SearchFilter(
    val contentType: ContentType = ContentType.ALL,
    val duration: Duration = Duration.ANY,
    val uploadDate: UploadDate = UploadDate.ANY,
    val sortType: SortType = SortType.RELEVANCE,
    val features: Set<SearchFeature> = emptySet(),
    val watchState: WatchState = WatchState.ANY,
) {
    val isDefault: Boolean
        get() = this == DEFAULT

    /** True while the type carries videos, so the video-only choices below can apply. */
    val supportsVideoFilters: Boolean
        get() = contentType != ContentType.CHANNELS && contentType != ContentType.PLAYLISTS

    /**
     * How many narrowing choices are active, for the badge on the filter button. The
     * video-only choices count only while they can apply: a Channels or Playlists search
     * must not badge duration, date, watched or feature picks it is ignoring.
     */
    val activeCount: Int
        get() =
            listOf(
                contentType != ContentType.ALL,
                sortType != SortType.RELEVANCE,
            ).count { it } +
                if (supportsVideoFilters) {
                    listOf(
                        duration != Duration.ANY,
                        uploadDate != UploadDate.ANY,
                        watchState != WatchState.ANY,
                    ).count { it } + features.size
                } else {
                    0
                }

    /**
     * The same filter under a new type. Switching to Channels or Playlists clears the
     * video-only choices instead of carrying them invisibly: they neither apply there
     * nor come back when the type changes again.
     */
    fun withContentType(type: ContentType): SearchFilter =
        if (type == ContentType.CHANNELS || type == ContentType.PLAYLISTS) {
            copy(
                contentType = type,
                duration = Duration.ANY,
                uploadDate = UploadDate.ANY,
                features = emptySet(),
                watchState = WatchState.ANY,
            )
        } else {
            copy(contentType = type)
        }

    companion object {
        val DEFAULT = SearchFilter()
    }
}

@Serializable
enum class ContentType {
    ALL,
    VIDEOS,
    SHORTS,
    CHANNELS,
    PLAYLISTS,
    MOVIES,
    LIVE,
}

/**
 * YouTube's own dialog offers exactly these two. Sort by upload date and by rating were retired —
 * their tokens still parse but no longer reorder anything (verified live 2026-09-14), so recency is
 * an [UploadDate] filter instead.
 */
@Serializable
enum class SortType {
    RELEVANCE,
    VIEW_COUNT,
}

/** YouTube moved these boundaries from four minutes to three when Shorts grew to three minutes. */
@Serializable
enum class Duration {
    ANY,
    UNDER_3_MINUTES,
    THREE_TO_20_MINUTES,
    OVER_20_MINUTES,
}

@Serializable
enum class UploadDate {
    ANY,
    LAST_HOUR,
    TODAY,
    THIS_WEEK,
    THIS_MONTH,
    THIS_YEAR,
}

/** Read against the user's watched threshold, the same line Home and Subscriptions hide by. */
@Serializable
enum class WatchState {
    ANY,
    UNWATCHED,
    WATCHED,
}

@Serializable
enum class SearchFeature {
    HD,
    FOUR_K,
    HDR,
    SUBTITLES,
    CREATIVE_COMMONS,
    THREE_SIXTY,
    VR180,
    THREE_D,
    LOCATION,
    PURCHASED,
}
