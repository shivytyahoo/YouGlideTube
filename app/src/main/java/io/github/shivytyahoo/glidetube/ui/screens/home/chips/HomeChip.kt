package io.github.shivytyahoo.glidetube.ui.screens.home.chips

import io.github.shivytyahoo.glidetube.data.model.Video

/** One chip above the Home feed. [key] is stable across loads and survives process death. */
internal sealed interface HomeChip {
    val key: String

    /** How long a loaded result stays fresh, in milliseconds. */
    val ttlMs: Long

    data object All : HomeChip {
        override val key = "all"
        override val ttlMs = 0L
    }

    /** Discover: popular videos from topics not yet liked, ranked without the taste. */
    data object Discover : HomeChip {
        override val key = "discover"
        override val ttlMs = 10 * MINUTE
    }

    /** One of YouTube's own topic channels, loaded by its first tab. */
    data class TopicChannel(
        val label: String,
        val channelId: String,
    ) : HomeChip {
        override val key = "topic-channel:$label"
        override val ttlMs = 10 * MINUTE
    }

    data class Topic(
        val label: String,
        val params: String?,
    ) : HomeChip {
        override val key = "topic:$label"
        override val ttlMs = 10 * MINUTE
    }

    companion object {
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
    }
}

internal sealed interface ChipFeed {
    data object Loading : ChipFeed

    data class Videos(
        val videos: List<Video>,
        /** More pages exist below: scrolling near the end loads the next one. */
        val hasMorePages: Boolean = false,
        /** A next page is loading now. */
        val isLoadingMore: Boolean = false,
        /** The last next-page load failed; the grid offers a retry. */
        val loadMoreFailed: Boolean = false,
    ) : ChipFeed

    data object Empty : ChipFeed

    data object Failed : ChipFeed
}

internal data class HomeChipsState(
    val chips: List<HomeChip> = listOf(HomeChip.All),
    val selected: String = HomeChip.All.key,
    val feed: ChipFeed? = null,
    val isRefreshing: Boolean = false,
) {
    val isAll: Boolean get() = selected == HomeChip.All.key
}

/**
 * Whether a restored chip selection survives publishing the chip row. On a cold start
 * the saved selection is restored before the server chips arrive, so a topic selection
 * is not in the row yet: resetting it to All there lost the restore every launch. The
 * selection is kept while the server chips are still outstanding, and once they land
 * it is kept only if it resolves — a topic the server no longer offers falls back.
 */
internal fun keepRestoredChipSelection(
    selectedKey: String,
    rowKeys: Set<String>,
    resolvable: Boolean,
    serverChipsArrived: Boolean,
): Boolean =
    selectedKey == HomeChip.All.key ||
        selectedKey in rowKeys ||
        resolvable ||
        !serverChipsArrived
