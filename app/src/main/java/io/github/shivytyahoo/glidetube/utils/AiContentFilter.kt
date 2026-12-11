package io.github.shivytyahoo.glidetube.utils

import io.github.shivytyahoo.glidetube.data.model.ShortVideo
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.FeedItem
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.FeedShelf
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.PostAttachment

/**
 * The AI Filter's one shared rule: when it is on, a positively AI-disclosed item is hidden;
 * anything whose AI status is unknown keeps showing. Every list in the app filters through
 * these functions, so the toggle behaves the same on Home, search, Explore, Subscriptions,
 * Up Next and the Shorts queue, and turning it off restores exactly what was hidden — the
 * callers keep their unfiltered lists and re-derive from them.
 */
@JvmName("withoutAiDisclosedVideos")
fun List<Video>.withoutAiDisclosed(enabled: Boolean): List<Video> = if (!enabled) this else filterNot { it.isAiDisclosed }

/**
 * Drops AI-disclosed video and Short items, and a post sharing an AI-disclosed video; channels,
 * playlists and posts without an attached AI-disclosed video carry no AI signal.
 */
@JvmName("withoutAiDisclosedItems")
fun List<FeedItem>.withoutAiDisclosed(enabled: Boolean): List<FeedItem> =
    if (!enabled) {
        this
    } else {
        filterNot { item ->
            when (item) {
                is FeedItem.VideoItem -> {
                    item.video.isAiDisclosed
                }

                is FeedItem.ShortItem -> {
                    item.video.isAiDisclosed
                }

                is FeedItem.PostItem -> {
                    (item.post.attachment as? PostAttachment.SharedVideo)?.video?.isAiDisclosed == true
                }

                else -> {
                    false
                }
            }
        }
    }

/** Drops AI-disclosed items from each shelf, and a shelf left with nothing in it. */
@JvmName("withoutAiDisclosedShelves")
fun List<FeedShelf>.withoutAiDisclosed(enabled: Boolean): List<FeedShelf> =
    if (!enabled) {
        this
    } else {
        mapNotNull { shelf ->
            shelf.copy(items = shelf.items.withoutAiDisclosed(true)).takeIf { it.items.isNotEmpty() }
        }
    }

/**
 * Whether this reel is AI-disclosed from any signal the app already holds: the list response
 * that produced it, or the watch-page description loaded for it. Unknown stays false.
 */
fun ShortVideo.hasAiDisclosure(): Boolean = isAiDisclosed || descriptionPage?.aiDisclosure != null
