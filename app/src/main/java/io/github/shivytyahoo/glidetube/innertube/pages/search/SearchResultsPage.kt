package io.github.shivytyahoo.glidetube.innertube.pages.search

import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.FeedItem
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.FeedShelf
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.videoOrNull

/**
 * One page of `/youtubei/v1/search`.
 *
 * The feed is not a flat list of videos: a creator query returns a channel card, a "Latest from"
 * shelf, inline Shorts strips and a community-posts shelf interleaved with the results, in the
 * order YouTube arranged them. [sections] preserves that order.
 */
data class SearchResultsPage(
    val sections: List<SearchSection> = emptyList(),
    val estimatedResults: Long? = null,
    val continuation: String? = null,
)

sealed interface SearchSection {
    data class Result(
        val item: FeedItem,
    ) : SearchSection

    data class Strip(
        val shelf: FeedShelf,
    ) : SearchSection
}

/**
 * The videos and Shorts YouTube ranked as results, in order. The strips between them are left out:
 * their Shorts carry no channel and no date, and the rest is YouTube's own suggestions, not a match.
 */
fun SearchResultsPage.resultVideos(): List<Video> = sections.mapNotNull { (it as? SearchSection.Result)?.item?.videoOrNull() }
